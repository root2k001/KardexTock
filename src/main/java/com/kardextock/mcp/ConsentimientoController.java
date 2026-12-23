package com.kardextock.mcp;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

import java.net.URI;
import java.security.Principal;

/** Pantalla en la que el usuario acepta o rechaza que una IA consulte el inventario. */
@Controller
@ConditionalOnProperty(name = "kardextock.mcp.habilitado", havingValue = "true")
public class ConsentimientoController {

    private final OAuth2AuthorizationService autorizaciones;

    public ConsentimientoController(OAuth2AuthorizationService autorizaciones) {
        this.autorizaciones = autorizaciones;
    }

    @GetMapping(McpSeguridadConfig.RUTA_CONSENTIMIENTO)
    public String mostrar(@RequestParam("client_id") String clienteId, @RequestParam("state") String estado,
                          Principal usuario, Model model) {
        OAuth2Authorization pendiente = autorizaciones.findByToken(estado, new OAuth2TokenType("state"));
        if (pendiente == null || !pendiente.getPrincipalName().equals(usuario.getName())) {
            return "redirect:/"; // solicitud vencida o de otro usuario
        }
        OAuth2AuthorizationRequest solicitud =
                pendiente.getAttribute(OAuth2AuthorizationRequest.class.getName());
        model.addAttribute("clienteId", clienteId);
        model.addAttribute("estado", estado);
        model.addAttribute("permiso", McpSeguridadConfig.PERMISO);
        // Se muestra a dónde irá el acceso, para que el usuario note si no es la IA que esperaba
        model.addAttribute("destino", URI.create(solicitud.getRedirectUri()).getHost());
        return "oauth2/consentimiento";
    }
}
