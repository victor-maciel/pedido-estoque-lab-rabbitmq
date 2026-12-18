package br.com.api_estoque.config;

import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Binding;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.Queue;
import org.springframework.amqp.rabbit.support.ListenerExecutionFailedException;
import org.springframework.amqp.support.converter.MessageConversionException;
import org.springframework.retry.RetryContext;
import org.springframework.retry.policy.SimpleRetryPolicy;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

/** Verifica a topologia e a política de retry sem precisar de um broker. */
class RabbitConfigTest {

    private final RabbitConfig config = new RabbitConfig();

    @Test
    void filaDePedidoCriadoDeveTerDlxEDlqConfigurados() {

        Queue fila = config.topologia().getDeclarablesByType(Queue.class).stream()
                .filter(q -> q.getName().equals("estoque.pedido-criado"))
                .findFirst().orElseThrow();

        assertThat(fila.isDurable()).isTrue();
        assertThat(fila.getArguments())
                .containsEntry("x-dead-letter-exchange", "pedido.dlx")
                .containsEntry("x-dead-letter-routing-key", "estoque.pedido-criado.dlq");
    }

    @Test
    void deveLigarAFilaPelaRoutingKeyEADlqPeloDlx() {

        Declarables declaracoes = config.topologia();

        assertThat(declaracoes.getDeclarablesByType(Binding.class))
                .extracting(Binding::getExchange, Binding::getDestination, Binding::getRoutingKey)
                .containsExactlyInAnyOrder(
                        tuple("pedido.events", "estoque.pedido-criado", "pedido.criado"),
                        tuple("pedido.dlx", "estoque.pedido-criado.dlq", "estoque.pedido-criado.dlq"));
    }

    private boolean repete(Throwable erro) {
        SimpleRetryPolicy politica = config.politicaDeRetry();
        RetryContext contexto = politica.open(null);
        politica.registerThrowable(contexto, new ListenerExecutionFailedException("falhou", erro));
        return politica.canRetry(contexto);
    }

    @Test
    void deveRepetirFalhaTecnica() {
        assertThat(repete(new RuntimeException("banco fora do ar"))).isTrue();
    }

    @Test
    void naoDeveRepetirJsonInvalido() {
        assertThat(repete(new MessageConversionException("JSON inválido"))).isFalse();
    }
}
