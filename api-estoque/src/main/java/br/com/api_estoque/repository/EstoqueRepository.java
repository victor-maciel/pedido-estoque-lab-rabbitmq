package br.com.api_estoque.repository;

import br.com.api_estoque.entity.Estoque;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Responsável pelo acesso aos dados do estoque.
 */
public interface EstoqueRepository extends JpaRepository<Estoque, Long> {

      /**
     * Busca um produto pelo nome, ignorando diferenças entre maiúsculas e minúsculas.
     */
    Optional<Estoque> findByProdutoIgnoreCase(String produto);
}