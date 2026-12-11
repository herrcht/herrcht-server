package io.github.herrcht.messaging.websocket;

import io.github.herrcht.messaging.service.ChatChannelService;
import io.github.herrcht.messaging.web.MessagingPrincipalResolver;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.core.Authentication;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebSocketChatConfig implements WebSocketMessageBrokerConfigurer {

    private static final String TOPIC_PREFIX = "/topic/chat.";
    private static final String APP_PREFIX = "/app/chat.";

    private final ChatChannelService chatChannelService;
    private final MessagingPrincipalResolver principalResolver;

    @Override
    public void configureMessageBroker(MessageBrokerRegistry registry) {
        registry.enableSimpleBroker("/topic");
        registry.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint("/ws/chat")
                .setAllowedOriginPatterns("*");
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
                    principalResolver.requireUserId(auth);
                    return message;
                }

                if (command == StompCommand.SUBSCRIBE || command == StompCommand.SEND) {
                    principalResolver.requireUserId(auth);
                    String destination = accessor.getDestination();
                    String channelCode = extractChannelCode(destination);
                    if (channelCode != null) {
                        boolean isStaff = principalResolver.hasAuthority(auth, "CHAT_STAFF_ACCESS");
                        chatChannelService.validateChannelAccess(channelCode, isStaff);
                    }
                }
                return message;
            }
        });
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
}