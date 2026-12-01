package lsit.Controllers;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Component;

// reads the id that Config.gitlabUserService put on the logged-in user
@Component
public class GitLabCurrentUser implements CurrentUser {

    @Override
    public String id() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof OAuth2User user) {
            return user.getAttribute("id");
        }
        throw new IllegalStateException("no logged-in GitLab user");
    }
}