package br.com.api_pedidos.producer;

import br.com.api_pedidos.event.PedidoCriado;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;

/**
 * Teste unitário: sem RabbitMQ. O RabbitTemplate é simulado e o teste
 * completa a confirmação do broker na mão.
 */
@ExtendWith(MockitoExtension.class)
class PedidoProducerTest {

    @Mock
    private RabbitTemplate rabbitTemplate;

    @InjectMocks
    private PedidoProducer pedidoProducer;

    private final PedidoCriado evento = new PedidoCriado(7L, "Victor", "Notebook", 2);

    /** Quando o producer publicar, completa a confirmação como o broker faria. */
    private void brokerResponde(boolean ack, ReturnedMessage devolvida) {
        doAnswer(invocacao -> {
            CorrelationData correlacao = invocacao.getArgument(4);
            if (devolvida != null) {
                correlacao.setReturned(devolvida);
            }
            correlacao.getFuture().complete(new CorrelationData.Confirm(ack, ack ? null : "sem espaço"));
            return null;
        }).when(rabbitTemplate).convertAndSend(
                any(String.class), any(String.class), any(Object.class),
                any(MessagePostProcessor.class), any(CorrelationData.class));
    }

    @Test
    void devePublicarNaExchangeComARoutingKeyPedidoCriado() {

        brokerResponde(true, null);

        CompletableFuture<Void> resultado = pedidoProducer.enviar(evento);

        verify(rabbitTemplate).convertAndSend(
                eq("pedido.events"), eq("pedido.criado"), eq(evento),
                any(MessagePostProcessor.class), any(CorrelationData.class));
        assertThat(resultado).isCompleted();
    }

    @Test
    void deveUsarOIdDoPedidoComoMessageIdESemTypeId() throws Exception {

        brokerResponde(true, null);

        pedidoProducer.enviar(evento);

        ArgumentCaptor<MessagePostProcessor> captor = ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(rabbitTemplate).convertAndSend(
                any(String.class), any(String.class), any(Object.class),
                captor.capture(), any(CorrelationData.class));

        MessageProperties props = new MessageProperties();
        props.setHeader("__TypeId__", "br.com.api_pedidos.event.PedidoCriado");
        Message depois = captor.getValue().postProcessMessage(new Message(new byte[0], props));

        assertThat(depois.getMessageProperties().getMessageId()).isEqualTo("7");
        assertThat(depois.getMessageProperties().getHeaders()).doesNotContainKey("__TypeId__");
    }

    @Test
    void deveFalharQuandoOBrokerRecusaAMensagem() {

        brokerResponde(false, null);

        assertThatThrownBy(() -> pedidoProducer.enviar(evento).join())
                .hasRootCauseInstanceOf(IllegalStateException.class)
                .hasMessageContaining("nack");
    }

    @Test
    void deveFalharQuandoNenhumaFilaRecebeAMensagem() {

        Message msg = new Message(new byte[0], new MessageProperties());
        brokerResponde(true, new ReturnedMessage(msg, 312, "NO_ROUTE", "pedido.events", "pedido.criado"));

        assertThatThrownBy(() -> pedidoProducer.enviar(evento).join())
                .hasRootCauseInstanceOf(IllegalStateException.class)
                .hasMessageContaining("sem rota");
    }
}
