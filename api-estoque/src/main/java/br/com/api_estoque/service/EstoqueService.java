package br.com.api_estoque.service;

import br.com.api_estoque.dto.request.EstoqueRequest;
import br.com.api_estoque.dto.response.EstoqueResponse;
import br.com.api_estoque.entity.Estoque;
import br.com.api_estoque.entity.ProcessamentoPedido;
import br.com.api_estoque.event.PedidoCriado;
import br.com.api_estoque.event.PedidoProcessado;
import br.com.api_estoque.exception.ResourceNotFoundException;
import br.com.api_estoque.mapper.EstoqueMapper;
import br.com.api_estoque.repository.EstoqueRepository;
import br.com.api_estoque.repository.ProcessamentoPedidoRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Contém as regras de negócio relacionadas ao estoque.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EstoqueService {

    private final EstoqueRepository estoqueRepository;
    private final EstoqueMapper estoqueMapper;
    private final ProcessamentoPedidoRepository processamentoRepository;

    /**
     * Cadastra um novo produto no estoque.
     */
    public EstoqueResponse criar(EstoqueRequest request) {

        Estoque estoque = estoqueMapper.toEntity(request);

        estoque.setDataAtualizacao(LocalDateTime.now());

        Estoque estoqueSalvo = estoqueRepository.save(estoque);

        return estoqueMapper.toResponse(estoqueSalvo);
    }

    /**
     * Busca um item do estoque pelo seu identificador.
     *
     * @throws ResourceNotFoundException caso o item não exista.
     */
    public EstoqueResponse buscarPorId(Long id) {

        Estoque estoque = estoqueRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Estoque não encontrado: " + id));

        return estoqueMapper.toResponse(estoque);
    }

    /**
     * Retorna todos os itens cadastrados no estoque.
     */
    public List<EstoqueResponse> listar() {

        return estoqueRepository.findAll()
                .stream()
                .map(estoqueMapper::toResponse)
                .toList();
    }

    /**
     * Atualiza os dados de um item existente no estoque.
     */
    public EstoqueResponse atualizar(Long id, EstoqueRequest request) {

        Estoque estoque = estoqueRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Estoque não encontrado: " + id));

        estoque.setProduto(request.produto());
        estoque.setQuantidade(request.quantidade());
        estoque.setDataAtualizacao(LocalDateTime.now());

        Estoque estoqueAtualizado = estoqueRepository.save(estoque);

        return estoqueMapper.toResponse(estoqueAtualizado);
    }

    /**
     * Remove um item existente do estoque.
     */
    public void excluir(Long id) {

        Estoque estoque = estoqueRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Estoque não encontrado: " + id));

        estoqueRepository.delete(estoque);
    }

    /**
     * Processa cada pedido uma única vez.
     */
    @Transactional // baixa e registro são gravados juntos, ou nenhum dos dois
    public PedidoProcessado processarPedido(PedidoCriado evento) {

        // 1. Este pedido já foi processado?
        ProcessamentoPedido anterior = processamentoRepository
                .findById(evento.getPedidoId())
                .orElse(null);

        // 2. Se sim, não mexe no saldo e repete a resposta original.
        if (anterior != null) {
            log.warn("Pedido {} já processado. Reenviando resultado {}.",
                    anterior.getPedidoId(), anterior.getStatus());

            return new PedidoProcessado(
                    anterior.getPedidoId(),
                    anterior.getStatus(),
                    anterior.getMotivo());
        }

        // 3. Se não, aplica a regra de negócio.
        PedidoProcessado resultado = decidir(evento);

        // 4. Registra que o pedido foi tratado.
        processamentoRepository.save(new ProcessamentoPedido(
                resultado.pedidoId(),
                resultado.status(),
                resultado.motivo(),
                LocalDateTime.now()));

        return resultado;
    }

   
    /**
     * Processa um pedido, dá baixa no estoque e devolve o resultado.
     */

    private PedidoProcessado decidir(PedidoCriado evento) {

        // Produto inexistente é uma resposta de negócio, não uma falha.
        Estoque estoque = estoqueRepository
                .findByProdutoIgnoreCase(evento.getProduto())
                .orElse(null);

        if (estoque == null) {
            return rejeitar(evento,
                    "Produto não encontrado no estoque: " + evento.getProduto());
        }

        if (estoque.getQuantidade() < evento.getQuantidade()) {
            return rejeitar(evento,
                    "Estoque insuficiente para o produto: " + evento.getProduto());
        }

        // Há saldo: dá baixa.
        estoque.setQuantidade(estoque.getQuantidade() - evento.getQuantidade());
        estoque.setDataAtualizacao(LocalDateTime.now());
        estoqueRepository.save(estoque);

        return new PedidoProcessado(evento.getPedidoId(), "APROVADO", null);
    }

    // Evita repetir a montagem do evento de rejeição.
    private PedidoProcessado rejeitar(PedidoCriado evento, String motivo) {
        return new PedidoProcessado(evento.getPedidoId(), "REJEITADO", motivo);
    }

}