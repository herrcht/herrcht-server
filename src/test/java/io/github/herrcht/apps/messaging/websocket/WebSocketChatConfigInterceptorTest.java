package io.github.herrcht.apps.messaging.websocket;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import io.github.herrcht.apps.messaging.exception.MessagingDomainException;
import io.github.herrcht.apps.messaging.service.ChatChannelService;
import io.github.herrcht.apps.messaging.web.MessagingPrincipalResolver;
import io.github.herrcht.apps.shared.config.CorsProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.serializer.SerializationException;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WebSocketChatConfigInterceptorTest {

    @Mock
    private ChatChannelService chatChannelService;
    @Mock
    private MessagingPrincipalResolver principalResolver;
    @Mock
    private CorsProperties corsProperties;
    @Mock
    private ObjectProvider<SessionRepository<? extends Session>> sessionRepositoryProvider;
    @Mock
    private SessionRepository<Session> sessionRepository;
    @Mock
    private MessageChannel messageChannel;

    private ChannelInterceptor inboundInterceptor;

    @BeforeEach
    void setUp() {
        WebSocketChatConfig config = new WebSocketChatConfig(
                chatChannelService,
                principalResolver,
                corsProperties,
                sessionRepositoryProvider
        );

        CapturingChannelRegistration registration = new CapturingChannelRegistration();
        config.configureClientInboundChannel(registration);
        inboundInterceptor = registration.capturedInterceptors.getFirst();
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void connect_resolvesAuthenticationFromStompTokenFallback() {
        String rawToken = "secret-token-123";
        UUID userId = UUID.randomUUID();

        Session session = mock(Session.class);
        SecurityContext context = mock(SecurityContext.class);
        Authentication auth = mock(Authentication.class);

        when(sessionRepositoryProvider.getIfAvailable()).thenReturn((SessionRepository) sessionRepository);
        when(sessionRepository.findById(rawToken)).thenReturn(session);
        when(session.isExpired()).thenReturn(false);
        when(session.getAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY))
                .thenReturn(context);
        when(context.getAuthentication()).thenReturn(auth);
        when(auth.isAuthenticated()).thenReturn(true);
        when(principalResolver.requireUserId(auth)).thenReturn(userId);

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setSessionId("s-1");
        accessor.addNativeHeader("X-Auth-Token", rawToken);
        accessor.setLeaveMutable(true);

        Message<byte[]> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
        Message<?> result = inboundInterceptor.preSend(msg, messageChannel);

        assertThat(result).isNotNull();
        verify(principalResolver).requireUserId(auth);
    }

    @Test
    void subscribe_validatesChannelAccessAndRedactsTokenInLogs() {
        String leakedToken = "tok_super_secreto_999";
        Authentication auth = mock(Authentication.class);
        UUID userId = UUID.randomUUID();

        when(principalResolver.requireUserId(auth)).thenReturn(userId);
        when(principalResolver.hasAuthority(auth, "CHAT_STAFF_ACCESS")).thenReturn(false);

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SUBSCRIBE);
        accessor.setSessionId("s-2");
        accessor.setUser(auth);
        accessor.setDestination("/topic/chat.GLOBAL?token=" + leakedToken);

        Logger logger = (Logger) LoggerFactory.getLogger(WebSocketChatConfig.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);

        try {
            Message<byte[]> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
            inboundInterceptor.preSend(msg, messageChannel);

            verify(chatChannelService).validateChannelAccess(userId, "GLOBAL?token=" + leakedToken, false);
            boolean leaked = appender.list.stream()
                    .anyMatch(event -> event.getFormattedMessage().contains(leakedToken));
            assertThat(leaked).isFalse();
        } finally {
            logger.detachAppender(appender);
        }
    }

    @Test
    void send_rejectsUnauthenticatedUser() {
        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.SEND);
        accessor.setSessionId("s-3");
        accessor.setDestination("/app/chat.global");

        when(principalResolver.requireUserId(null))
                .thenThrow(new MessagingDomainException(io.github.herrcht.apps.shared.exception.ErrorCode.UNAUTHENTICATED));

        Message<byte[]> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThatThrownBy(() -> inboundInterceptor.preSend(msg, messageChannel))
                .isInstanceOf(MessagingDomainException.class);
    }

    @Test
    @SuppressWarnings({"rawtypes", "unchecked"})
    void connect_treatsRepositoryFailureAsUnauthenticatedWithoutLeakingToken() {
        String rawToken = "corrupted-session-token";

        when(sessionRepositoryProvider.getIfAvailable()).thenReturn((SessionRepository) sessionRepository);
        when(sessionRepository.findById(rawToken))
                .thenThrow(new SerializationException("Cannot deserialize"));
        when(principalResolver.requireUserId(null))
                .thenThrow(new MessagingDomainException(
                        io.github.herrcht.apps.shared.exception.ErrorCode.UNAUTHENTICATED
                ));

        StompHeaderAccessor accessor = StompHeaderAccessor.create(StompCommand.CONNECT);
        accessor.setSessionId("s-corrupt");
        accessor.addNativeHeader("X-Auth-Token", rawToken);
        accessor.setLeaveMutable(true);

        Message<byte[]> msg = MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());

        assertThatThrownBy(() -> inboundInterceptor.preSend(msg, messageChannel))
                .isInstanceOf(MessagingDomainException.class);
    }

    private static final class CapturingChannelRegistration extends ChannelRegistration {
        private final List<ChannelInterceptor> capturedInterceptors = new ArrayList<>();

        @Override
        public ChannelRegistration interceptors(ChannelInterceptor... interceptors) {
            if (interceptors != null) {
                capturedInterceptors.addAll(List.of(interceptors));
            }
            return super.interceptors(interceptors);
        }
    }
}