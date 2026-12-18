package br.com.api_estoque.producer;

import br.com.api_estoque.event.PedidoProcessado;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessagePostProcessor;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.core.ReturnedMessage;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.util.concurrent.CompletionException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.verify;

/** Sem RabbitMQ: o teste completa a confirmação do broker na mão. */
@ExtendWith(MockitoExtension.class)
class PedidoProcessadoProducerTest {

    @Mock
    private RabbitTemplate rabbitTemplate;

    @InjectMocks
    private PedidoProcessadoProducer producer;

    private final PedidoProcessado evento =
            new PedidoProcessado(5L, "REJEITADO", "Estoque insuficiente");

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
    void devePublicarNaExchangeComARoutingKeyPedidoProcessado() {

        brokerResponde(true, null);

        assertThatCode(() -> producer.enviar(evento)).doesNotThrowAnyException();

        verify(rabbitTemplate).convertAndSend(
                eq("pedido.events"), eq("pedido.processado"), eq(evento),
                any(MessagePostProcessor.class), any(CorrelationData.class));
    }

    @Test
    void deveUsarOIdDoPedidoComoMessageIdESemTypeId() throws Exception {

        brokerResponde(true, null);

        producer.enviar(evento);

        ArgumentCaptor<MessagePostProcessor> captor = ArgumentCaptor.forClass(MessagePostProcessor.class);
        verify(rabbitTemplate).convertAndSend(
                any(String.class), any(String.class), any(Object.class),
                captor.capture(), any(CorrelationData.class));

        MessageProperties props = new MessageProperties();
        props.setHeader("__TypeId__", "br.com.api_estoque.event.PedidoProcessado");
        Message depois = captor.getValue().postProcessMessage(new Message(new byte[0], props));

        assertThat(depois.getMessageProperties().getMessageId()).isEqualTo("5");
        assertThat(depois.getMessageProperties().getHeaders()).doesNotContainKey("__TypeId__");
    }

    @Test
    void deveLancarExcecaoQuandoOBrokerRecusaParaQueAMensagemNaoSejaConfirmada() {

        brokerResponde(false, null);

        // Sem exceção, o consumer daria ack na mensagem de origem e a resposta se perderia.
        assertThatThrownBy(() -> producer.enviar(evento))
                .isInstanceOf(CompletionException.class)
                .hasMessageContaining("nack");
    }

    @Test
    void deveLancarExcecaoQuandoNenhumaFilaRecebeAMensagem() {

        Message msg = new Message(new byte[0], new MessageProperties());
        brokerResponde(true, new ReturnedMessage(msg, 312, "NO_ROUTE", "pedido.events", "pedido.processado"));

        assertThatThrownBy(() -> producer.enviar(evento))
                .isInstanceOf(CompletionException.class)
                .hasMessageContaining("sem rota");
    }
}
