package br.com.api_pedidos.config;

import io.swagger.v3.oas.models.ExternalDocumentation;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Configuração do Swagger (OpenAPI).
 * Responsável por gerar a documentação da API.
 */
@Configuration
public class OpenApiConfig {

    @Bean
    public OpenAPI customOpenAPI() {

        return new OpenAPI()

                .info(new Info()
                        .title("API Pedidos")
                        .description("""
                                API responsável pelo gerenciamento de pedidos.

                                Projeto desenvolvido para estudo de:
                                - Spring Boot 3
                                - RabbitMQ
                                - PostgreSQL
                                - Docker
                                - Microsserviços
                                """)
                        .version("1.0.0")
                        .contact(new Contact()
                                .name("Victor Maciel")
                                .url("https://github.com/victor-maciel")
                                .email("victor@email.com"))
                        .license(new License()
                                .name("MIT License")))

                .externalDocs(new ExternalDocumentation()
                        .description("Repositório do Projeto")
                        .url("https://github.com/victor-maciel/pedido-estoque-lab-rabbitmq"));
    }

}