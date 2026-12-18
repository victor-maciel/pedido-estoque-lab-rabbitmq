package br.com.api_pedidos.config;

import br.com.api_pedidos.exception.BusinessException;
import br.com.api_pedidos.exception.ResourceNotFoundException;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.support.ListenerExecutionFailedException;
import org.springframework.amqp.support.converter.MessageConversionException;
import org.springframework.retry.RetryContext;
import org.springframework.retry.policy.SimpleRetryPolicy;

import static org.assertj.core.api.Assertions.assertThat;

/** Verifica a topologia e a política de retry sem precisar de um broker. */
class RabbitConfigTest {

    private final RabbitConfig config = new RabbitConfig();

    @Test
    void filaDeProcessadoDeveTerDlxEDlqConfigurados() {

        Declarables declaracoes = config.topologia();

        Queue fila = declaracoes.getDeclarablesByType(Queue.class).stream()
                .filter(q -> q.getName().equals("pedidos.pedido-processado"))
                .findFirst().orElseThrow();

        assertThat(fila.isDurable()).isTrue();
        assertThat(fila.getArguments())
                .containsEntry("x-dead-letter-exchange", "pedido.dlx")
                .containsEntry("x-dead-letter-routing-key", "pedidos.pedido-processado.dlq");
    }

    @Test
    void deveLigarAFilaPelaRoutingKeyEADlqPeloDlx() {

        Declarables declaracoes = config.topologia();

        assertThat(declaracoes.getDeclarablesByType(Binding.class))
                .extracting(Binding::getExchange, Binding::getDestination, Binding::getRoutingKey)
                .containsExactlyInAnyOrder(
                        org.assertj.core.groups.Tuple.tuple("pedido.events", "pedidos.pedido-processado", "pedido.processado"),
                        org.assertj.core.groups.Tuple.tuple("pedido.dlx", "pedidos.pedido-processado.dlq", "pedidos.pedido-processado.dlq"));
    }

    private boolean repete(Throwable erro) {
        SimpleRetryPolicy politica = config.politicaDeRetry();
        RetryContext contexto = politica.open(null);
        politica.registerThrowable(contexto,
                new ListenerExecutionFailedException("falhou", erro));
        return politica.canRetry(contexto);
    }

    @Test
    void deveRepetirFalhaTecnica() {
        assertThat(repete(new RuntimeException("banco fora do ar"))).isTrue();
    }

    @Test
    void naoDeveRepetirFalhasQueRepetirNaoResolve() {
        assertThat(repete(new MessageConversionException("JSON inválido"))).isFalse();
        assertThat(repete(new ResourceNotFoundException("Pedido não encontrado"))).isFalse();
        assertThat(repete(new BusinessException("Status inválido"))).isFalse();
        assertThat(repete(new IllegalArgumentException("No enum constant"))).isFalse();
    }
}
