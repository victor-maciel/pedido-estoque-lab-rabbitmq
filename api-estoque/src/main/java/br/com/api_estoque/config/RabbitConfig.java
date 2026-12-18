package br.com.api_estoque.config;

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
 * Topologia do RabbitMQ e comportamento do consumidor da API de Estoque.
 *
 * Fluxo:  pedido.events (topic) --pedido.criado--> estoque.pedido-criado
 * Falha:  pedido.dlx (direct)   ----------------> estoque.pedido-criado.dlq
 *
 * A fila de resultados (pedidos.pedido-processado) pertence à API de Pedidos:
 * ela precisa ter subido ao menos uma vez para a fila existir.
 */
@Configuration
public class RabbitConfig {

    public static final String EXCHANGE = "pedido.events";
    public static final String DLX = "pedido.dlx";

    public static final String ROUTING_KEY_CRIADO = "pedido.criado";
    public static final String ROUTING_KEY_PROCESSADO = "pedido.processado";

    public static final String FILA_CRIADO = "estoque.pedido-criado";
    public static final String FILA_CRIADO_DLQ = "estoque.pedido-criado.dlq";

    public static final int MAX_TENTATIVAS = 3;
    public static final long INTERVALO_MS = 2000L;

    @Bean
    public Declarables topologia() {

        TopicExchange eventos = new TopicExchange(EXCHANGE, true, false);
        DirectExchange dlx = new DirectExchange(DLX, true, false);

        // Mensagem rejeitada (nack sem requeue) é reenviada pelo broker ao DLX.
        Queue fila = QueueBuilder.durable(FILA_CRIADO)
                .deadLetterExchange(DLX)
                .deadLetterRoutingKey(FILA_CRIADO_DLQ)
                .build();
        Queue dlq = QueueBuilder.durable(FILA_CRIADO_DLQ).build();

        Binding bindingFila = BindingBuilder.bind(fila).to(eventos).with(ROUTING_KEY_CRIADO);
        Binding bindingDlq = BindingBuilder.bind(dlq).to(dlx).with(FILA_CRIADO_DLQ);

        return new Declarables(eventos, dlx, fila, dlq, bindingFila, bindingDlq);
    }

    /** JSON <-> objeto. O tipo vem do parâmetro do listener (sem type headers). */
    @Bean
    public MessageConverter messageConverter(ObjectMapper objectMapper) {
        return new Jackson2JsonMessageConverter(objectMapper);
    }

    /**
     * 3 tentativas no total para falhas técnicas. JSON inválido não adianta
     * repetir: vai direto para a DLQ.
     */
    @Bean
    public SimpleRetryPolicy politicaDeRetry() {
        Map<Class<? extends Throwable>, Boolean> classificacao = Map.of(
                MessageConversionException.class, false);

        // traverseCauses=true: olha a causa dentro de ListenerExecutionFailedException.
        return new SimpleRetryPolicy(MAX_TENTATIVAS, classificacao, true, true);
    }

    @Bean
    public SimpleRabbitListenerContainerFactory rabbitListenerContainerFactory(
            SimpleRabbitListenerContainerFactoryConfigurer configurer,
            ConnectionFactory connectionFactory,
            SimpleRetryPolicy politicaDeRetry) {

        SimpleRabbitListenerContainerFactory factory = new SimpleRabbitListenerContainerFactory();

        // Aplica spring.rabbitmq.listener.simple.* e o conversor JSON.
        configurer.configure(factory, connectionFactory);

        // Retry de 2 s; esgotado, rejeita sem devolver à fila e o broker envia à DLQ.
        factory.setAdviceChain(RetryInterceptorBuilder.stateless()
                .retryPolicy(politicaDeRetry)
                .backOffOptions(INTERVALO_MS, 1.0, INTERVALO_MS)
                .recoverer(new RejectAndDontRequeueRecoverer())
                .build());

        return factory;
    }
}
