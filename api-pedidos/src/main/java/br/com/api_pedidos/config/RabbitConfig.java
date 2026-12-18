package br.com.api_pedidos.config;

import br.com.api_pedidos.exception.BusinessException;
import br.com.api_pedidos.exception.ResourceNotFoundException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.amqp.core.TopicExchange;
import org.springframework.amqp.rabbit.config.RetryInterceptorBuilder;
import org.springframework.amqp.rabbit.config.SimpleRabbitListenerContainerFactory;
import org.springframework.amqp.rabbit.connection.ConnectionFactory;
import org.springframework.amqp.rabbit.retry.RejectAndDontRequeueRecoverer;
import org.springframework.amqp.support.converter.Jackson2JsonMessageConverter;
import org.springframework.amqp.support.converter.MessageConversionException;
import org.springframework.amqp.support.converter.MessageConverter;
import org.springframework.boot.autoconfigure.amqp.SimpleRabbitListenerContainerFactoryConfigurer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.retry.policy.SimpleRetryPolicy;

import java.util.Map;

/**
 * Topologia do RabbitMQ e comportamento do consumidor da API de Pedidos.
 *
 * Fluxo:  pedido.events (topic) --pedido.processado--> pedidos.pedido-processado
 * Falha:  pedido.dlx (direct)   --------------------> pedidos.pedido-processado.dlq
 *
 * Tudo é declarado aqui: ao conectar, o Spring cria o que ainda não existe
 * (declarar de novo algo igual é permitido e não faz nada).
 */
@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "pedido.events";
    public static final String DLX = "pedido.dlx";

    public static final String ROUTING_KEY_CRIADO = "pedido.criado";
    public static final String ROUTING_KEY_PROCESSADO = "pedido.processado";

    public static final String FILA_PROCESSADO = "pedidos.pedido-processado";
    public static final String FILA_PROCESSADO_DLQ = "pedidos.pedido-processado.dlq";

    public static final int MAX_TENTATIVAS = 3;
    public static final long INTERVALO_MS = 2000L;

    @Bean
    public Declarables topologia() {

        TopicExchange eventos = new TopicExchange(EXCHANGE, true, false);
        DirectExchange dlx = new DirectExchange(DLX, true, false);

        // Quando a mensagem é rejeitada (nack sem requeue), o broker a reenvia
        // para o DLX usando a routing key da DLQ.
        Queue fila = QueueBuilder.durable(FILA_PROCESSADO)
                .deadLetterExchange(DLX)
                .deadLetterRoutingKey(FILA_PROCESSADO_DLQ)
                .build();
        Queue dlq = QueueBuilder.durable(FILA_PROCESSADO_DLQ).build();

        Binding bindingFila = BindingBuilder.bind(fila).to(eventos).with(ROUTING_KEY_PROCESSADO);
        Binding bindingDlq = BindingBuilder.bind(dlq).to(dlx).with(FILA_PROCESSADO_DLQ);

        return new Declarables(eventos, dlx, fila, dlq, bindingFila, bindingDlq);
    }

    /**
     * Converte objeto Java em JSON e vice-versa. O tipo vem do parâmetro do
     * listener, então cada serviço pode ter a sua própria classe de evento.
     */
    @Bean
    public MessageConverter messageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }

    /**
     * Quais falhas repetem: 3 tentativas no total. Falhas que repetir não
     * resolve (JSON inválido, pedido inexistente, status inválido) vão direto
     * para a DLQ.
     */
    @Bean
    public SimpleRetryPolicy politicaDeRetry() {
        Map<Class<? extends Throwable>, Boolean> classificacao = Map.of(
                MessageConversionException.class, false,
                ResourceNotFoundException.class, false,
                BusinessException.class, false,
                IllegalArgumentException.class, false);

        // traverseCauses=true: olha a causa dentro de ListenerExecutionFailedException.
        // Qualquer outra exceção repete (defaultValue=true).
        return new SimpleRetryPolicy(MAX_TENTATIVAS, classificacao, true, true);
    }

    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            SimpleRabbitListenerContainerFactoryConfigurer configurer,
            ConnectionFactory connectionFactory,
            SimpleRetryPolicy politicaDeRetry) {

        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();

        // Aplica as propriedades spring.rabbitmq.listener.simple.* e o conversor JSON.
        configurer.configure(factory, connectionFactory);

        // Retry com intervalo fixo de 2 s. Esgotadas as tentativas, o recoverer
        // rejeita sem devolver à fila, e o broker manda a mensagem para a DLQ.
        factory.setAdviceChain(RetryInterceptorBuilder.stateless()
                .retryPolicy(politicaDeRetry)
                .backOffOptions(INTERVALO_MS, 1.0, INTERVALO_MS)
                .recoverer(new RejectAndDontRequeueRecoverer())
                .build());

        return factory;
    }
}
