package br.com.api_pedidos.mapper;

import br.com.api_pedidos.dto.request.PedidoRequest;
import br.com.api_pedidos.dto.response.PedidoResponse;
import br.com.api_pedidos.entity.Pedido;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * Responsável pela conversão entre Pedido e seus DTOs.
 */
@Mapper(componentModel = "spring")
public interface PedidoMapper {

    /**
     * Converte os dados recebidos da API para uma entidade Pedido.
     */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "status", ignore = true)
    @Mapping(target = "dataCriacao", ignore = true)
    @Mapping(target = "motivo", ignore = true)
    Pedido toEntity(PedidoRequest request);

    /**
     * Converte uma entidade Pedido para o DTO de resposta.
     */
    PedidoResponse toResponse(Pedido pedido);

}