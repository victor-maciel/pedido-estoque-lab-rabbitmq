package br.com.api_estoque.service;

import br.com.api_estoque.entity.Estoque;
import br.com.api_estoque.entity.ProcessamentoPedido;
import br.com.api_estoque.event.PedidoCriado;
import br.com.api_estoque.event.PedidoProcessado;
import br.com.api_estoque.mapper.EstoqueMapper;
import br.com.api_estoque.repository.EstoqueRepository;
import br.com.api_estoque.repository.ProcessamentoPedidoRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Testa a regra de baixa de estoque e a idempotência (processarPedido).
 */
@ExtendWith(MockitoExtension.class)
class EstoqueServiceTest {

    @Mock
    private EstoqueRepository estoqueRepository;

    @Mock
    private EstoqueMapper estoqueMapper;

    @Mock
    private ProcessamentoPedidoRepository processamentoRepository;

    @InjectMocks
    private EstoqueService estoqueService;

    private Estoque mouseComSaldo(int quantidade) {
        return Estoque.builder()
                .id(1L)
                .produto("Mouse")
                .quantidade(quantidade)
                .dataAtualizacao(LocalDateTime.now())
                .build();
    }

    private PedidoCriado pedido(Long id, String produto, int quantidade) {
        return new PedidoCriado(id, "Victor", produto, quantidade);
    }

    @Test
    void deveAprovarEDarBaixaQuandoHaSaldo() {

        Estoque mouse = mouseComSaldo(10);
        when(processamentoRepository.findById(5L)).thenReturn(Optional.empty());
        when(estoqueRepository.findByProdutoIgnoreCase("Mouse")).thenReturn(Optional.of(mouse));

        PedidoProcessado resultado = estoqueService.processarPedido(pedido(5L, "Mouse", 2));

        assertThat(resultado.status()).isEqualTo("APROVADO");
        assertThat(resultado.motivo()).isNull();
        assertThat(mouse.getQuantidade()).isEqualTo(8);
        verify(estoqueRepository).save(mouse);
    }

    @Test
    void deveRejeitarSemAlterarOSaldoQuandoNaoHaSaldoSuficiente() {

        Estoque mouse = mouseComSaldo(1);
        when(processamentoRepository.findById(6L)).thenReturn(Optional.empty());
        when(estoqueRepository.findByProdutoIgnoreCase("Mouse")).thenReturn(Optional.of(mouse));

        PedidoProcessado resultado = estoqueService.processarPedido(pedido(6L, "Mouse", 5));

        assertThat(resultado.status()).isEqualTo("REJEITADO");
        assertThat(resultado.motivo()).contains("Estoque insuficiente");
        assertThat(mouse.getQuantidade()).isEqualTo(1);
        verify(estoqueRepository, never()).save(any());
    }

    @Test
    void deveRejeitarQuandoOProdutoNaoExiste() {

        when(processamentoRepository.findById(7L)).thenReturn(Optional.empty());
        when(estoqueRepository.findByProdutoIgnoreCase("Fantasma")).thenReturn(Optional.empty());

        PedidoProcessado resultado = estoqueService.processarPedido(pedido(7L, "Fantasma", 1));

        assertThat(resultado.status()).isEqualTo("REJEITADO");
        assertThat(resultado.motivo()).contains("Produto não encontrado");
        verify(estoqueRepository, never()).save(any());
    }

    @Test
    void deveRegistrarOProcessamentoNaMesmaOperacaoDaBaixa() {

        when(processamentoRepository.findById(5L)).thenReturn(Optional.empty());
        when(estoqueRepository.findByProdutoIgnoreCase("Mouse"))
                .thenReturn(Optional.of(mouseComSaldo(10)));

        estoqueService.processarPedido(pedido(5L, "Mouse", 2));

        ArgumentCaptor<ProcessamentoPedido> registro =
                ArgumentCaptor.forClass(ProcessamentoPedido.class);
        verify(processamentoRepository).save(registro.capture());

        assertThat(registro.getValue().getPedidoId()).isEqualTo(5L);
        assertThat(registro.getValue().getStatus()).isEqualTo("APROVADO");
    }

    @Test
    void naoDeveDarBaixaDuasVezesParaOMesmoPedido() {

        // O pedido 5 já foi aprovado em um processamento anterior.
        ProcessamentoPedido anterior =
                new ProcessamentoPedido(5L, "APROVADO", null, LocalDateTime.now());
        when(processamentoRepository.findById(5L)).thenReturn(Optional.of(anterior));

        PedidoProcessado resultado = estoqueService.processarPedido(pedido(5L, "Mouse", 2));

        // Devolve a resposta original, para quem ainda não a recebeu...
        assertThat(resultado.pedidoId()).isEqualTo(5L);
        assertThat(resultado.status()).isEqualTo("APROVADO");

        // ...mas não toca no saldo nem cria novo registro.
        verify(estoqueRepository, never()).findByProdutoIgnoreCase(any());
        verify(estoqueRepository, never()).save(any());
        verify(processamentoRepository, never()).save(any());
    }

    @Test
    void deveRepetirTambemAsRejeicoesComOMotivoOriginal() {

        ProcessamentoPedido anterior = new ProcessamentoPedido(
                6L, "REJEITADO", "Estoque insuficiente para o produto: Mouse",
                LocalDateTime.now());
        when(processamentoRepository.findById(6L)).thenReturn(Optional.of(anterior));

        PedidoProcessado resultado = estoqueService.processarPedido(pedido(6L, "Mouse", 2));

        assertThat(resultado.status()).isEqualTo("REJEITADO");
        assertThat(resultado.motivo()).isEqualTo("Estoque insuficiente para o produto: Mouse");
    }
}
