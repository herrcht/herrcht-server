package io.github.herrcht.apps.messaging.websocket;

import io.github.herrcht.apps.messaging.exception.MessagingDomainException;
import io.github.herrcht.apps.messaging.service.ChatChannelService;
import io.github.herrcht.apps.messaging.web.MessagingPrincipalResolver;
import io.github.herrcht.apps.shared.config.CorsProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.socket.server.support.DefaultHandshakeHandler;

import java.net.InetSocketAddress;
import java.security.Principal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Slf4j
@Configuration(proxyBeanMethods = false)
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebSocketChatConfig implements WebSocketMessageBrokerConfigurer {
    private static final String TOPIC_PREFIX = "/topic/chat.";
    private static final String APP_PREFIX = "/app/chat.";
    private static final String AUTH_HEADER = "X-Auth-Token";
    private static final String TOKEN_QUERY_PARAM = "token";
    private static final String WS_AUTH_ATTR = "HERRCHT_WS_AUTHENTICATION";

    private final ChatChannelService chatChannelService;
    private final MessagingPrincipalResolver principalResolver;
    private final CorsProperties corsProperties;
    private final ObjectProvider<SessionRepository<? extends Session>> sessionRepositoryProvider;

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic");
        registry.setApplicationDestinationPrefixes("/app");
    }

    private static String firstNonBlank(String... candidates) {
        for (String candidate : candidates) {
            if (candidate != null && !candidate.isBlank()) {
                return candidate.trim();
            }
        }
        return null;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        String[] allowedOrigins = resolveAllowedOrigins();

        registry.addEndpoint("/ws/chat")
                .setAllowedOriginPatterns(allowedOrigins)
                .addInterceptors(new SessionTokenHandshakeInterceptor())
                .setHandshakeHandler(new AuthenticatedHandshakeHandler());
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
                if (accessor == null || accessor.getCommand() == null) {
                    return message;
                }

                StompCommand command = accessor.getCommand();
                Authentication auth = (accessor.getUser() instanceof Authentication a) ? a : null;

                if (command == StompCommand.CONNECT) {
                    // Fallback: se o token não veio no handshake (?token= ou header HTTP), tenta resolver via frame STOMP CONNECT
                    if (auth == null || !auth.isAuthenticated()) {
                        String stompToken = firstNonBlank(
                                accessor.getFirstNativeHeader(AUTH_HEADER),
                                accessor.getFirstNativeHeader(AUTH_HEADER.toLowerCase())
                        );
                        Authentication resolvedFromStomp = resolveAuthenticationFromToken(stompToken);
                        if (resolvedFromStomp != null) {
                            accessor.setUser(resolvedFromStomp);
                            auth = resolvedFromStomp;
                        }
                    }

                    try {
                        UUID userId = principalResolver.requireUserId(auth);
                        log.info("Chat audit [WS_CONNECTED]: userId={}, sessionId={}", userId, accessor.getSessionId());
                    } catch (MessagingDomainException ex) {
                        log.warn("Chat audit [WS_AUTH_FAILED]: sessionId={}, code={}",
                                accessor.getSessionId(), ex.getErrorCode().name());
                        throw ex;
                    }
                    return message;
                }

                if (command == StompCommand.DISCONNECT) {
                    UUID userId = resolveUserIdSafely(auth);
                    log.info("Chat audit [WS_DISCONNECTED]: userId={}, sessionId={}", userId, accessor.getSessionId());
                    return message;
                }

                if (command == StompCommand.SUBSCRIBE || command == StompCommand.SEND) {
                    UUID userId;
                    try {
                        userId = principalResolver.requireUserId(auth);
                    } catch (MessagingDomainException ex) {
                        log.warn("Chat audit [WS_COMMAND_UNAUTHENTICATED]: command={}, sessionId={}, destination={}",
                                command.name(), accessor.getSessionId(), sanitizeForLog(accessor.getDestination()));
                        throw ex;
                    }
                    String destination = accessor.getDestination();
                    String channelCode = extractChannelCode(destination);
                    if (channelCode != null) {
                        boolean isStaff = principalResolver.hasAuthority(auth, "CHAT_STAFF_ACCESS");
                        chatChannelService.validateChannelAccess(userId, channelCode, isStaff);
                    }
                }
                return message;
            }
        });
    }

    private UUID resolveUserIdSafely(Authentication auth) {
        try {
            return principalResolver.requireUserId(auth);
        } catch (Exception ignored) {
            return null;
        }
    }

    private String[] resolveAllowedOrigins() {
        List<String> configured = corsProperties.getAllowedOrigins();
        if (configured == null || configured.isEmpty()) {
            return new String[]{"http://localhost:*", "http://127.0.0.1:*"};
        }
        return configured.toArray(String[]::new);
    }

    private Authentication resolveAuthenticationFromToken(String rawToken) {
        if (rawToken == null || rawToken.isBlank()) {
            return null;
        }
        SessionRepository<? extends Session> repo = sessionRepositoryProvider.getIfAvailable();
        if (repo == null) {
            return null;
        }
        Session session;
        try {
            session = repo.findById(rawToken.trim());
        } catch (Exception ex) {
            log.warn("Chat audit [WS_SESSION_UNREADABLE]: treating session as invalid ({})",
                    ex.getClass().getSimpleName());
            return null;
        }
        if (session == null || session.isExpired()) {
            return null;
        }
        Object contextObj = session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY);
        if (contextObj instanceof SecurityContext securityContext) {
            Authentication auth = securityContext.getAuthentication();
            if (auth != null && auth.isAuthenticated()) {
                return auth;
            }
        }
        return null;
    }

    private String extractChannelCode(String destination) {
        if (destination == null) {
            return null;
        }
        if (destination.startsWith(TOPIC_PREFIX)) {
            return destination.substring(TOPIC_PREFIX.length());
        }
        if (destination.startsWith(APP_PREFIX)) {
            return destination.substring(APP_PREFIX.length());
        }
        return null;
    }

    private static String resolveRemoteAddr(ServerHttpRequest request) {
        if (request instanceof ServletServerHttpRequest servletRequest) {
            return servletRequest.getServletRequest().getRemoteAddr();
        }
        InetSocketAddress remoteAddress = request.getRemoteAddress();
        if (remoteAddress == null) {
            return "unknown";
        }
        return remoteAddress.getAddress() != null
                ? remoteAddress.getAddress().getHostAddress()
                : remoteAddress.getHostString();
    }

    private static String sanitizeForLog(String value) {
        return value == null ? "" : value.replaceAll("\\p{Cntrl}", " ");
    }

    /**
     * Vincula a Authentication resolvida no handshake como Principal da sessão WebSocket/STOMP.
     */
    private static class AuthenticatedHandshakeHandler extends DefaultHandshakeHandler {
        @Override
        protected Principal determineUser(
                ServerHttpRequest request,
                WebSocketHandler wsHandler,
                Map<String, Object> attributes
        ) {
            Object auth = attributes.get(WS_AUTH_ATTR);
            if (auth instanceof Authentication authentication) {
                return authentication;
            }
            return super.determineUser(request, wsHandler, attributes);
        }
    }

    /**
     * Extrai X-Auth-Token do header HTTP (clientes nativos) ou ?token= da query string
     * (clientes Web/PWA, onde o navegador bloqueia headers customizados no handshake WS).
     */
    private class SessionTokenHandshakeInterceptor implements HandshakeInterceptor {
        @Override
        public boolean beforeHandshake(
                ServerHttpRequest request,
                ServerHttpResponse response,
                WebSocketHandler wsHandler,
                Map<String, Object> attributes
        ) {
            if (request.getPrincipal() instanceof Authentication existingAuth && existingAuth.isAuthenticated()) {
                attributes.put(WS_AUTH_ATTR, existingAuth);
                return true;
            }

            String token = null;
            if (request instanceof ServletServerHttpRequest servletRequest) {
                var httpServletReq = servletRequest.getServletRequest();
                token = firstNonBlank(
                        httpServletReq.getHeader(AUTH_HEADER),
                        httpServletReq.getParameter(TOKEN_QUERY_PARAM)
                );
            } else {
                token = request.getHeaders().getFirst(AUTH_HEADER);
            }

            Authentication resolved = resolveAuthenticationFromToken(token);
            if (resolved != null) {
                attributes.put(WS_AUTH_ATTR, resolved);
            } else if (token != null) {
                log.warn("Chat audit [WS_HANDSHAKE_INVALID_TOKEN]: remoteAddr={}", resolveRemoteAddr(request));
            }
            return true;
        }

        @Override
        public void afterHandshake(
                ServerHttpRequest request,
                ServerHttpResponse response,
                WebSocketHandler wsHandler,
                Exception exception
        ) {
            // No-op
        }
    }
}