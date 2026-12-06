package fr.cineresa.utilisateurs.service;

import fr.cineresa.utilisateurs.api.UserDtos;
import fr.cineresa.utilisateurs.domain.User;
import fr.cineresa.utilisateurs.repository.UserRepository;
import fr.cineresa.utilisateurs.web.ConflictException;
import fr.cineresa.utilisateurs.web.NotFoundException;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@Transactional
public class UserService {
    private final UserRepository userRepository;

    public UserService(UserRepository userRepository) {
        this.userRepository = userRepository;
    }

    public UserDtos.Response create(UserDtos.Request request) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("EMAIL_ALREADY_EXISTS", "Cette adresse e-mail est déjà utilisée");
        }
        return toResponse(userRepository.save(new User(request.nom().trim(), email, request.role())));
    }

    @Transactional(readOnly = true)
    public List<UserDtos.Response> findAll() {
        return userRepository.findAll(Sort.by("id")).stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public UserDtos.Response findById(Long id) {
        return toResponse(requireUser(id));
    }

    public UserDtos.Response update(Long id, UserDtos.Request request) {
        User user = requireUser(id);
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCaseAndIdNot(email, id)) {
            throw new ConflictException("EMAIL_ALREADY_EXISTS", "Cette adresse e-mail est déjà utilisée");
        }
        user.update(request.nom().trim(), email, request.role());
        return toResponse(user);
    }

    public void deactivate(Long id) {
        requireUser(id).deactivate();
    }

    private User requireUser(Long id) {
        return userRepository.findById(id)
                .orElseThrow(() -> new NotFoundException("USER_NOT_FOUND", "Utilisateur introuvable : " + id));
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private UserDtos.Response toResponse(User user) {
        return new UserDtos.Response(user.getId(), user.getNom(), user.getEmail(),
                user.getRole(), user.isActif());
    }
}
