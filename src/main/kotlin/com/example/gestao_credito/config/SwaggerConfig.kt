package com.example.gestao_credito.config

import io.swagger.v3.oas.models.ExternalDocumentation
import io.swagger.v3.oas.models.OpenAPI
import io.swagger.v3.oas.models.info.Contact
import io.swagger.v3.oas.models.info.Info
import io.swagger.v3.oas.models.info.License
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration

@Configuration
class SwaggerConfig {

    @Bean
    fun apiInfo(): OpenAPI {
        return OpenAPI()
            .info(
                Info()
                    .title("API de Gestão de Créditos para Parceiros")
                    .description("API para gerenciamento de créditos de parceiros em uma plataforma B2B")
                    .version("1.0.0")
                    .contact(
                        Contact()
                            .name("Equipe de Desenvolvimento")
                            .email("dev@exemplo.com")
                    )
                    .license(
                        License()
                            .name("Licença Privada")
                    )
            )
            .externalDocs(
                ExternalDocumentation()
                    .description("Documentação adicional")
                    .url("https://exemplo.com/docs")
            )
    }
}