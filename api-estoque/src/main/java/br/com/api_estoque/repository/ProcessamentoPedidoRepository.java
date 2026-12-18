package br.com.api_estoque.repository;

import br.com.api_estoque.entity.ProcessamentoPedido;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessamentoPedidoRepository
        extends JpaRepository<ProcessamentoPedido, Long> {
}