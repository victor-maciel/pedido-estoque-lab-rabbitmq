package br.com.api_estoque.controller;

import br.com.api_estoque.dto.request.EstoqueRequest;
import br.com.api_estoque.dto.response.EstoqueResponse;
import br.com.api_estoque.service.EstoqueService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * Expõe os endpoints HTTP para gerenciamento do estoque.
 */
@RestController
@RequestMapping("/estoques")
@RequiredArgsConstructor
public class EstoqueController {

    private final EstoqueService estoqueService;

    /**
     * Cadastra um novo item no estoque.
     */
    @PostMapping
    public ResponseEntity<EstoqueResponse> criar(
            @Valid @RequestBody EstoqueRequest request) {

        EstoqueResponse response = estoqueService.criar(request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }

    /**
     * Lista todos os itens do estoque.
     */
    @GetMapping
    public ResponseEntity<List<EstoqueResponse>> listar() {

        return ResponseEntity.ok(
                estoqueService.listar()
        );
    }

    /**
     * Busca um item do estoque pelo identificador.
     */
    @GetMapping("/{id}")
    public ResponseEntity<EstoqueResponse> buscarPorId(
            @PathVariable Long id) {

        return ResponseEntity.ok(
                estoqueService.buscarPorId(id)
        );
    }

    /**
     * Atualiza um item existente no estoque.
     */
    @PutMapping("/{id}")
    public ResponseEntity<EstoqueResponse> atualizar(
            @PathVariable Long id,
            @Valid @RequestBody EstoqueRequest request) {

        return ResponseEntity.ok(
                estoqueService.atualizar(id, request)
        );
    }

    /**
     * Remove um item existente do estoque.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(
            @PathVariable Long id) {

        estoqueService.excluir(id);

        return ResponseEntity.noContent().build();
    }
}