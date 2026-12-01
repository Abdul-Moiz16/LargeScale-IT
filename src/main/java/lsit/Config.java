package lsit;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class Config {

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http) throws Exception {
        http
            .csrf(c -> c.disable())
            .oauth2Login(o -> o
                .userInfoEndpoint(u -> u.userService(this::gitlabUserService)))
                .authorizeHttpRequests(a -> a
                .requestMatchers("/restaurants/**", "/orders/**", "/user").authenticated()
                .anyRequest().permitAll());
        return http.build();
    }

    // loads the user from GitLab, turns owned GitLab groups into ROLE_..., and builds the issuer#sub user id
    private OAuth2User gitlabUserService(OAuth2UserRequest userRequest) {
        var oauth2user = new DefaultOAuth2UserService().loadUser(userRequest);
        var issuer = userRequest.getClientRegistration().getProviderDetails().getIssuerUri();

        List<GrantedAuthority> authorities = new ArrayList<>(oauth2user.getAuthorities());
        List<String> groups = oauth2user.getAttribute("https://gitlab.org/claims/groups/owner");
        if (groups != null) {
            for (String g : groups) {
                authorities.add(new SimpleGrantedAuthority("ROLE_" + g));
            }
        }

        Map<String, Object> attributes = new HashMap<>(oauth2user.getAttributes());
        attributes.put("id", issuer + "#" + oauth2user.getName());
        return new DefaultOAuth2User(authorities, attributes, "id");
    }
}