package com.kardextock.mcp;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Por defecto el servidor MCP no existe, y no se puede encender sin un secreto. */
@SpringBootTest
class ServidorMcpApagadoTest {

    @Autowired WebApplicationContext ctx;

    @Test
    void apagadoNoPublicaNada() throws Exception {
        assertEquals(0, ctx.getBeanNamesForType(InventarioMcp.class).length);
        var mvc = MockMvcBuilders.webAppContextSetup(ctx).apply(springSecurity()).build();
        for (String ruta : List.of("/mcp", "/oauth2/token")) {
            mvc.perform(post(ruta).with(user("admin")).with(csrf())).andExpect(status().isNotFound());
        }
    }

    @Test
    void encenderloExigeUnSecretoLargo() {
        for (String secreto : new String[]{null, "", "corto"}) {
            var mcp = new McpProperties(true, "kardextock-mcp", secreto, List.of());
            assertThrows(IllegalStateException.class, mcp::validar);
        }
    }
}
