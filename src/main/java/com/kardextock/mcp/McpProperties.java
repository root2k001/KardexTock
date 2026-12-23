package com.kardextock.mcp;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

/**
 * Datos del servidor MCP (propiedades kardextock.mcp.*).
 *
 * @param clienteId     identificador que la IA presenta al conectarse; no es secreto
 * @param clienteSecreto secreto de ese cliente (MCP_CLIENTE_SECRETO); obligatorio si el servidor está habilitado
 * @param redirecciones direcciones a las que se puede devolver al usuario después de autorizar
 */
@ConfigurationProperties("kardextock.mcp")
public record McpProperties(boolean habilitado, String clienteId, String clienteSecreto, List<String> redirecciones) {

    static final int LARGO_MINIMO_SECRETO = 32;

    /** Solo se comprueba al habilitar el servidor: es preferible no arrancar que quedar expuesto. */
    void validar() {
        if (clienteSecreto == null || clienteSecreto.length() < LARGO_MINIMO_SECRETO) {
            throw new IllegalStateException("Con MCP_HABILITADO=true hay que definir MCP_CLIENTE_SECRETO con al menos "
                    + LARGO_MINIMO_SECRETO + " caracteres");
        }
    }
}
