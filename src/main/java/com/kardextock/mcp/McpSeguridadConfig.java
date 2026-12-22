package com.kardextock.mcp;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcOperations;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.server.authorization.InMemoryOAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.JdbcOAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationConsentService;
import org.springframework.security.oauth2.server.authorization.OAuth2AuthorizationService;
import org.springframework.security.oauth2.server.authorization.client.InMemoryRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.settings.ClientSettings;
import org.springframework.security.oauth2.server.authorization.settings.OAuth2TokenFormat;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;
import org.springframework.security.oauth2.server.resource.web.BearerTokenAuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.time.Duration;
import java.util.Set;

/**
 * Acceso al servidor MCP (/mcp) con OAuth 2.1, como pide la especificación de MCP. La aplicación
 * cumple los dos papeles: emite los tokens y los comprueba.
 * <ol>
 *   <li>La IA llama a /mcp sin token y recibe un 401 que indica dónde autorizarse.</li>
 *   <li>El usuario inicia sesión en KardexTock con su cuenta de siempre y acepta el permiso.</li>
 *   <li>La IA recibe un token de una hora que solo sirve para /mcp, nunca la contraseña.</li>
 * </ol>
 * Solo existe un cliente, con su secreto: no hay registro abierto de clientes.
 */
@Configuration
@ConditionalOnProperty(name = "kardextock.mcp.habilitado", havingValue = "true")
@EnableConfigurationProperties(McpProperties.class)
public class McpSeguridadConfig {

    /** Único permiso que se concede: consultar el inventario. */
    static final String PERMISO = "inventario.leer";
    static final String RUTA_MCP = "/mcp";
    private static final String RUTA_METADATOS = "/.well-known/oauth-protected-resource";
    private static final Set<String> CONCESIONES = Set.of("authorization_code", "refresh_token");
    private static final Set<String> METODOS_CLIENTE = Set.of("client_secret_basic", "client_secret_post");
    static final String RUTA_CONSENTIMIENTO = "/oauth2/consentimiento";

    /** Rutas de OAuth: autorizar, canjear y revocar tokens, y su documento de descubrimiento. */
    @Bean
    @Order(-1)
    SecurityFilterChain filtroOauth(HttpSecurity http) throws Exception {
        http
                .oauth2AuthorizationServer(servidor -> {
                    http.securityMatcher(servidor.getEndpointsMatcher());
                    servidor.authorizationEndpoint(autorizar -> autorizar.consentPage(RUTA_CONSENTIMIENTO));
                    // Se anuncia solo lo que el único cliente puede usar
                    servidor.authorizationServerMetadataEndpoint(m -> m.authorizationServerMetadataCustomizer(
                            datos -> datos.scope(PERMISO)
                                    .grantTypes(tipos -> tipos.retainAll(CONCESIONES))
                                    .tokenEndpointAuthenticationMethods(metodos -> metodos.retainAll(METODOS_CLIENTE))
                                    .tlsClientCertificateBoundAccessTokens(false)));
                })
                .authorizeHttpRequests(auth -> auth.anyRequest().authenticated())
                .exceptionHandling(e -> e.authenticationEntryPoint(new LoginUrlAuthenticationEntryPoint("/login")));
        return http.build();
    }

    /** El servidor MCP: exige un token con el permiso de lectura, sin sesión ni cookies (por eso no usa CSRF). */
    @Bean
    @Order(0)
    SecurityFilterChain filtroMcp(HttpSecurity http, OAuth2AuthorizationService autorizaciones,
                                  UserDetailsService usuarios) throws Exception {
        http
                .securityMatcher(RUTA_MCP, RUTA_MCP + "/**", RUTA_METADATOS + "/**")
                .authorizeHttpRequests(auth -> auth.anyRequest().hasAuthority("SCOPE_" + PERMISO))
                .oauth2ResourceServer(recurso -> recurso
                        .opaqueToken(token -> token.introspector(new ComprobadorDeTokens(autorizaciones, usuarios)))
                        .authenticationEntryPoint(sinToken())
                        // "resource" debe ser exactamente la dirección que el usuario escribe en la IA
                        .protectedResourceMetadata(metadatos -> metadatos.protectedResourceMetadataCustomizer(
                                datos -> datos.resource(direccion(RUTA_MCP)).authorizationServer(direccion(""))
                                        .resourceName("KardexTock").scope(PERMISO)
                                        .tlsClientCertificateBoundAccessTokens(false))))
                .sessionManagement(sesion -> sesion.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(csrf -> csrf.disable());
        return http.build();
    }

    /** El 401 indica dónde están los metadatos de /mcp, que a su vez dicen dónde autorizarse. */
    private static BearerTokenAuthenticationEntryPoint sinToken() {
        BearerTokenAuthenticationEntryPoint entrada = new BearerTokenAuthenticationEntryPoint();
        entrada.setResourceMetadataParameterResolver(peticion -> direccion(RUTA_METADATOS + RUTA_MCP));
        return entrada;
    }

    /** Dirección pública de una ruta, según la petición actual (en Render, la de https://...onrender.com). */
    private static String direccion(String ruta) {
        return ServletUriComponentsBuilder.fromCurrentContextPath().path(ruta).toUriString();
    }

    @Bean
    RegisteredClientRepository clientesOauth(McpProperties mcp, PasswordEncoder passwordEncoder) {
        mcp.validar();
        return new InMemoryRegisteredClientRepository(RegisteredClient.withId("kardextock-mcp")
                .clientId(mcp.clienteId())
                .clientName("Asistente de IA")
                .clientSecret(passwordEncoder.encode(mcp.clienteSecreto()))
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_POST)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .authorizationGrantType(AuthorizationGrantType.REFRESH_TOKEN)
                .redirectUris(uris -> uris.addAll(mcp.redirecciones()))
                .scope(PERMISO)
                .clientSettings(ClientSettings.builder().requireProofKey(true).requireAuthorizationConsent(true).build())
                .tokenSettings(TokenSettings.builder()
                        // Token opaco: se busca en la base en cada petición, así que se puede revocar
                        .accessTokenFormat(OAuth2TokenFormat.REFERENCE)
                        .accessTokenTimeToLive(Duration.ofHours(1))
                        .refreshTokenTimeToLive(Duration.ofDays(30))
                        // Sin rotación: si el servidor gratuito está dormido, la IA puede perder la respuesta
                        // con el token nuevo y quedaría desconectada. El cliente ya se identifica con su secreto.
                        .reuseRefreshTokens(true)
                        .build())
                .build());
    }

    /** En la base de datos, para que la conexión sobreviva a los reinicios del servidor. */
    @Bean
    OAuth2AuthorizationService autorizacionesOauth(JdbcOperations jdbc, RegisteredClientRepository clientes) {
        return new JdbcOAuth2AuthorizationService(jdbc, clientes);
    }

    /** En memoria: tras un reinicio, solo se vuelve a preguntar a quien se conecte de nuevo. */
    @Bean
    OAuth2AuthorizationConsentService consentimientosOauth() {
        return new InMemoryOAuth2AuthorizationConsentService();
    }

    @Bean
    AuthorizationServerSettings ajustesOauth() {
        return AuthorizationServerSettings.builder().build();
    }
}
