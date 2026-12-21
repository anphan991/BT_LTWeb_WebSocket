package lt_web.security;

import java.util.List;
import lombok.RequiredArgsConstructor;
import lt_web.entity.User;
import lt_web.repository.UserJpaRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService {
    private final UserJpaRepository userJpaRepository;

    @Override
    public UserDetails loadUserByUsername(String login) throws UsernameNotFoundException {
        if (login == null || login.isBlank()) {
            throw new UsernameNotFoundException("Vui lòng nhập username hoặc email.");
        }
        List<User> matches = userJpaRepository.findByLoginWithRole(login.trim());
        if (matches.isEmpty()) {
            throw new UsernameNotFoundException("Không tìm thấy username hoặc email: " + login);
        }
        return CustomUserDetails.from(matches.get(0));
    }
}
