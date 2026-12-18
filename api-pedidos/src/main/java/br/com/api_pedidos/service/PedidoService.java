package br.com.api_pedidos.service;

import br.com.api_pedidos.dto.request.PedidoRequest;
import br.com.api_pedidos.dto.response.PedidoResponse;
import br.com.api_pedidos.entity.Pedido;
import br.com.api_pedidos.enums.StatusPedido;
import br.com.api_pedidos.event.PedidoCriado;
import br.com.api_pedidos.exception.ResourceNotFoundException;
import br.com.api_pedidos.mapper.PedidoMapper;
import br.com.api_pedidos.entity.OutboxEvento;
import br.com.api_pedidos.config.RabbitConfig;
import br.com.api_pedidos.repository.OutboxEventoRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import br.com.api_pedidos.repository.PedidoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import br.com.api_pedidos.event.PedidoProcessado;
import br.com.api_pedidos.exception.BusinessException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/*
 * Responsável pelas regras de negócio relacionadas aos pedidos.
 *
 * Após criar o pedido no banco, grava um evento na outbox para publicar no RabbitMQ
 * para permitir que outros serviços reajam à criação do pedido.
 */

@Slf4j 
@Service
@RequiredArgsConstructor
public class PedidoService {

    private final PedidoRepository pedidoRepository;
    private final PedidoMapper pedidoMapper;
    private final OutboxEventoRepository outboxRepository;
    private final ObjectMapper objectMapper;

    /**
     * Cria um novo pedido.
     *
     * Transactional Outbox: o evento é gravado na tabela outbox_eventos
     * na mesma transação do pedido; o OutboxRelay o publica no RabbitMQ depois.
     */
    @Transactional
    public PedidoResponse criar(PedidoRequest request) {

        Pedido pedido = pedidoMapper.toEntity(request);

        pedido.setStatus(StatusPedido.PENDENTE);
        pedido.setDataCriacao(LocalDateTime.now());

        Pedido pedidoSalvo = pedidoRepository.save(pedido);

        PedidoCriado evento = new PedidoCriado(
                pedidoSalvo.getId(),
                pedidoSalvo.getCliente(),
                pedidoSalvo.getProduto(),
                pedidoSalvo.getQuantidade()
        );

        outboxRepository.save(OutboxEvento.builder()
                .routingKey(RabbitConfig.ROUTING_KEY_CRIADO)
                .mensagemId(String.valueOf(pedidoSalvo.getId()))
                .payload(serializar(evento))
                .criadoEm(LocalDateTime.now())
                .build());

        return pedidoMapper.toResponse(pedidoSalvo);
    }

    /**
     * Busca um pedido pelo seu identificador.
     *
     * @throws ResourceNotFoundException caso o pedido não exista.
     */
    public PedidoResponse buscarPorId(Long id) {

        Pedido pedido = pedidoRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Pedido não encontrado: " + id));

        return pedidoMapper.toResponse(pedido);
    }

    /**
     * Retorna todos os pedidos cadastrados.
     */
    public List<PedidoResponse> listar() {

        return pedidoRepository.findAll()
                .stream()
                .map(pedidoMapper::toResponse)
                .toList();
    }

    /**
     * Atualiza os dados de um pedido existente.
     */
    public PedidoResponse atualizar(Long id, PedidoRequest request) {

        Pedido pedido = pedidoRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Pedido não encontrado: " + id));

        pedido.setCliente(request.cliente());
        pedido.setProduto(request.produto());
        pedido.setQuantidade(request.quantidade());

        Pedido pedidoAtualizado = pedidoRepository.save(pedido);

        return pedidoMapper.toResponse(pedidoAtualizado);
    }

    /**
     * Remove um pedido existente.
     */
    public void excluir(Long id) {

        Pedido pedido = pedidoRepository.findById(id)
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Pedido não encontrado: " + id));

        pedidoRepository.delete(pedido);
    }

    /**
     * Atualiza o pedido com o resultado enviado pela API de Estoque.
     */
    @Transactional // leitura e gravação acontecem na mesma transação
    public void processarResultado(PedidoProcessado evento) {

        // 1. Localiza o pedido citado no evento.
        Pedido pedido = pedidoRepository.findById(evento.pedidoId())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Pedido não encontrado: " + evento.pedidoId()));

        // 2. Só um pedido PENDENTE pode receber resultado.
        //    Se a mesma mensagem chegar duas vezes, a segunda é ignorada.
        if (pedido.getStatus() != StatusPedido.PENDENTE) {
            log.warn("Pedido {} já está {}. Evento ignorado.",
                    pedido.getId(), pedido.getStatus());
            return;
        }

        // 3. Converte o texto do evento para o enum.
        StatusPedido novoStatus = StatusPedido.valueOf(evento.status());

        // 4. O Estoque só pode aprovar ou rejeitar.
        if (novoStatus != StatusPedido.APROVADO
                && novoStatus != StatusPedido.REJEITADO) {
            throw new BusinessException(
                    "Status inválido no evento: " + evento.status());
        }

        // 5. Atualiza o pedido e guarda o motivo (preenchido na rejeição).
        pedido.setStatus(novoStatus);
        pedido.setMotivo(evento.motivo());
        pedidoRepository.save(pedido);

        log.info("Pedido {} atualizado para {}. Motivo: {}",
                pedido.getId(), novoStatus, evento.motivo());
    }

    private String serializar(PedidoCriado evento) {
        try {
            return objectMapper.writeValueAsString(evento);
        } catch (JsonProcessingException e) {
            // Desfaz a transação: sem evento, o pedido não deve ser salvo.
            throw new IllegalStateException("Falha ao serializar PedidoCriado", e);
        }
    }

}
