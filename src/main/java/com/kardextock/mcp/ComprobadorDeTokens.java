package com.kardextock.mcp;

import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.oauth2.core.DefaultOAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticatedPrincipal;
import org.springframework.security.oauth2.core.OAuth2TokenIntrospectionClaimNames;
import org.springframework.security.oauth2.server.authorization.OAuth2Authorization;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2TokenType;
import org.springframework.security.oauth2.server.resource.introspection.BadOpaqueTokenException;
import org.springframework.security.oauth2.server.resource.introspection.OpaqueTokenIntrospector;

import java.util.List;
import java.util.Map;

/**
 * Comprueba en cada petición que el token exista, siga vigente y que su dueño aún pueda entrar:
 * desactivar a un usuario corta también el acceso de su IA.
 */
class ComprobadorDeTokens implements OpaqueTokenIntrospector {

    private final OAuth2AuthorizationService autorizaciones;
    private final UserDetailsService usuarios;

    ComprobadorDeTokens(OAuth2AuthorizationService autorizaciones, UserDetailsService usuarios) {
        this.autorizaciones = autorizaciones;
        this.usuarios = usuarios;
    }

    @Override
    public OAuth2AuthenticatedPrincipal introspect(String token) {
        OAuth2Authorization autorizacion = autorizaciones.findByToken(token, OAuth2TokenType.ACCESS_TOKEN);
        if (autorizacion == null || !autorizacion.getAccessToken().isActive()
                || !usuarioActivo(autorizacion.getPrincipalName())) {
            throw new BadOpaqueTokenException("El token no es válido o venció");
        }
        OAuth2AccessToken acceso = autorizacion.getAccessToken().getToken();
        List<GrantedAuthority> permisos = acceso.getScopes().stream()
                .<GrantedAuthority>map(permiso -> new SimpleGrantedAuthority("SCOPE_" + permiso)).toList();
        return new DefaultOAuth2AuthenticatedPrincipal(autorizacion.getPrincipalName(), Map.of(
                OAuth2TokenIntrospectionClaimNames.SUB, autorizacion.getPrincipalName(),
                OAuth2TokenIntrospectionClaimNames.IAT, acceso.getIssuedAt(),
                OAuth2TokenIntrospectionClaimNames.EXP, acceso.getExpiresAt()), permisos);
    }

    private boolean usuarioActivo(String username) {
        try {
            UserDetails usuario = usuarios.loadUserByUsername(username);
            return usuario.isEnabled();
        } catch (UsernameNotFoundException e) {
            return false;
        }
    }
}
