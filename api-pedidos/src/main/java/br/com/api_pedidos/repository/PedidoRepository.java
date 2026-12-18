package br.com.api_pedidos.repository;

import br.com.api_pedidos.entity.Pedido;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Responsável pelo acesso aos dados dos pedidos.
 */
public interface PedidoRepository extends JpaRepository<Pedido, Long> {
}