package com.attendance.security;

import com.attendance.model.UserStatus;
import com.attendance.repository.UserRepository;
import com.attendance.service.AccessService;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessagingException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.stereotype.Component;

/** NFR-SEC-06: JWT required on CONNECT; a Teacher can only subscribe to sessions of their own classes. */
@Component
@RequiredArgsConstructor
public class StompAuthInterceptor implements ChannelInterceptor {
    private static final Pattern TOPIC = Pattern.compile("^/topic/sessions/(\\d+)$");
    private final JwtService jwt;
    private final UserRepository users;
    private final AccessService access;

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor acc = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (acc == null || acc.getCommand() == null) return message;
        StompCommand cmd = acc.getCommand();

        if (cmd == StompCommand.CONNECT) {
            String header = acc.getFirstNativeHeader("Authorization");
            if (header == null || !header.startsWith("Bearer ")) throw new MessagingException("Unauthorized");
            Long userId = jwt.parseUserId(header.substring(7).trim()).orElseThrow(() -> new MessagingException("Unauthorized"));
            var user = users.findById(userId).filter(u -> u.getStatus() == UserStatus.ACTIVE)
                    .orElseThrow(() -> new MessagingException("Unauthorized"));
            AuthUser principal = new AuthUser(user.getId(), user.getEmail(), user.getRole());
            acc.setUser(new UsernamePasswordAuthenticationToken(principal, null,
                    List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole().name()))));
        } else if (cmd == StompCommand.SUBSCRIBE) {
            if (!(acc.getUser() instanceof Authentication auth) || !(auth.getPrincipal() instanceof AuthUser u))
                throw new MessagingException("Unauthorized");
            Matcher m = TOPIC.matcher(acc.getDestination() == null ? "" : acc.getDestination());
            if (!m.matches() || !access.canViewSession(u, Long.valueOf(m.group(1))))
                throw new MessagingException("Forbidden");
        } else if (cmd == StompCommand.SEND) {
            throw new MessagingException("Clients cannot send messages");
        }
        return message;
    }
}
