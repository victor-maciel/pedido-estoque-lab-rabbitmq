package br.com.api_pedidos.repository;

import br.com.api_pedidos.entity.OutboxEvento;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OutboxEventoRepository extends JpaRepository<OutboxEvento, Long> {

    /** Próximos eventos ainda não publicados, na ordem em que foram criados. */
    List<OutboxEvento> findTop50ByPublicadoEmIsNullOrderByIdAsc();
}
