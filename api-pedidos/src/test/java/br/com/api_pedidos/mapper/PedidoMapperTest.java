package br.com.api_pedidos.mapper;

import br.com.api_pedidos.dto.request.PedidoRequest;
import br.com.api_pedidos.dto.response.PedidoResponse;
import br.com.api_pedidos.entity.Pedido;
import br.com.api_pedidos.enums.StatusPedido;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import static org.assertj.core.api.Assertions.assertThat;

class PedidoMapperTest {

    private final PedidoMapper mapper = Mappers.getMapper(PedidoMapper.class);

    @Test
    void deveIncluirOMotivoNaResposta() {

        Pedido pedido = Pedido.builder()
                .id(2L).cliente("Victor").produto("Mouse").quantidade(888)
                .status(StatusPedido.REJEITADO)
                .motivo("Estoque insuficiente para o produto: Mouse")
                .build();

        PedidoResponse resposta = mapper.toResponse(pedido);

        assertThat(resposta.status()).isEqualTo("REJEITADO");
        assertThat(resposta.motivo()).isEqualTo("Estoque insuficiente para o produto: Mouse");
    }

    @Test
    void naoDeveAceitarOMotivoVindoDoCliente() {

        Pedido pedido = mapper.toEntity(new PedidoRequest("Victor", "Mouse", 2));

        // O motivo só é definido pelo resultado do Estoque, nunca pela requisição.
        assertThat(pedido.getMotivo()).isNull();
    }
}
