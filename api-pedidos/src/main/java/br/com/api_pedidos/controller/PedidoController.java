package br.com.api_pedidos.controller;

import br.com.api_pedidos.dto.request.PedidoRequest;
import br.com.api_pedidos.dto.response.PedidoResponse;
import br.com.api_pedidos.service.PedidoService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Expõe os endpoints HTTP para gerenciamento dos pedidos.
 */
@RestController
@RequestMapping("/pedidos")
@RequiredArgsConstructor
public class PedidoController {

    private final PedidoService pedidoService;

    /**
     * Cria um novo pedido.
     */
    @PostMapping
    public ResponseEntity<PedidoResponse> criar(
            @Valid @RequestBody PedidoRequest request) {

        PedidoResponse response = pedidoService.criar(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    /**
     * Lista todos os pedidos cadastrados.
     */
    @GetMapping
    public ResponseEntity<List<PedidoResponse>> listar() {

        return ResponseEntity.ok(
                pedidoService.listar()
        );
    }

    /**
     * Busca um pedido pelo seu identificador.
     */
    @GetMapping("/{id}")
    public ResponseEntity<PedidoResponse> buscarPorId(
            @PathVariable Long id) {

         return ResponseEntity.ok(
                pedidoService.buscarPorId(id)
        );
    }

    /**
     * Atualiza os dados de um pedido existente.
     */
    @PutMapping("/{id}")
    public ResponseEntity<PedidoResponse> atualizar(
            @PathVariable Long id,
            @Valid @RequestBody PedidoRequest request) {

        return ResponseEntity.ok(
                pedidoService.atualizar(id, request)
        );
    }

    /**
     * Remove um pedido existente.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable Long id) {

        pedidoService.excluir(id);

        return ResponseEntity.noContent().build();
    }
}