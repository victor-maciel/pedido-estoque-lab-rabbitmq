package br.com.api_estoque.mapper;

import br.com.api_estoque.dto.request.EstoqueRequest;
import br.com.api_estoque.dto.response.EstoqueResponse;
import br.com.api_estoque.entity.Estoque;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

/**
 * Responsável pela conversão entre Estoque e seus DTOs.
 */
@Mapper(componentModel = "spring")
public interface EstoqueMapper {

    /**
     * Converte os dados recebidos da API para uma entidade Estoque.
     */
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "dataAtualizacao", ignore = true)
    Estoque toEntity(EstoqueRequest request);

    /**
     * Converte uma entidade Estoque para o DTO de resposta.
     */
    EstoqueResponse toResponse(Estoque estoque);
}