package com.sena.scrum.service;

import com.sena.scrum.exception.BusinessRuleException;
import com.sena.scrum.model.entity.User;
import com.sena.scrum.model.enums.Role;
import com.sena.scrum.model.enums.ScrumRole;
import com.sena.scrum.repository.ProjectMembershipRepository;
import com.sena.scrum.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;

import java.util.Arrays;
import java.util.Objects;

/** Resource authorization always uses current database membership, never JWT/global Scrum roles. */
@Service
@RequiredArgsConstructor
public class ProjectAuthorizationService {
    private final UserRepository userRepository;
    private final ProjectMembershipRepository membershipRepository;

    public User currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            throw new InsufficientAuthenticationException("Usuario no autenticado");
        }
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new InsufficientAuthenticationException("Usuario no autenticado"));
    }

    public boolean isAdmin(User user) {
        return user != null && ("ADMIN".equals(user.getGlobalRole()) || user.getRole() == Role.ROLE_ADMINISTRADOR);
    }

    public void requireActor(User actor) {
        if (actor == null || !Objects.equals(currentUser().getId(), actor.getId())) {
            throw new AccessDeniedException("Actor no autorizado");
        }
    }

    public void requireSelf(Long userId) {
        if (!Objects.equals(currentUser().getId(), userId)) {
            throw new AccessDeniedException("Usuario no autorizado");
        }
    }

    public void requireAdmin() {
        if (!isAdmin(currentUser())) throw new AccessDeniedException("Se requiere un administrador");
    }

    /** Preserves existing project-creation capability; it grants no access to existing projects. */
    public void requireProjectCreation() {
        User user = currentUser();
        if (isAdmin(user) || user.getRole() == Role.ROLE_PRODUCT_OWNER) return;
        if (membershipRepository.findByUserId(user.getId()).stream()
                .noneMatch(member -> member.getScrumRole() == ScrumRole.PRODUCT_OWNER)) {
            throw new AccessDeniedException("No tienes permiso para crear proyectos");
        }
    }

    public String roleForProject(Long projectId) {
        User user = currentUser();
        if (isAdmin(user)) return "ADMIN";
        return membershipRepository.findByProjectIdAndUserId(projectId, user.getId())
                .map(member -> member.getScrumRole().name())
                .orElseThrow(() -> new AccessDeniedException("No tienes acceso a este proyecto"));
    }

    public boolean canRead(Long projectId) {
        User user = currentUser();
        return projectId != null && (isAdmin(user)
                || membershipRepository.findByProjectIdAndUserId(projectId, user.getId()).isPresent());
    }

    public void requireRead(Long projectId) {
        if (!canRead(projectId)) throw new AccessDeniedException("No tienes acceso a este proyecto");
    }

    public void requireRoles(Long projectId, ScrumRole... roles) {
        User user = currentUser();
        if (projectId != null && isAdmin(user)) return;
        boolean allowed = projectId != null && membershipRepository.findByProjectIdAndUserId(projectId, user.getId())
                .map(member -> Arrays.asList(roles).contains(member.getScrumRole())).orElse(false);
        if (!allowed) throw new AccessDeniedException("No tienes permiso para esta operación en el proyecto");
    }

    public void requireAssignee(Long projectId, Long userId) {
        if (membershipRepository.findByProjectIdAndUserId(projectId, userId).isEmpty()) {
            throw new BusinessRuleException("El usuario asignado debe pertenecer al proyecto");
        }
    }

    public void requireSameProject(Long expected, Long actual) {
        if (expected == null || !Objects.equals(expected, actual)) {
            throw new BusinessRuleException("Los recursos deben pertenecer al mismo proyecto");
        }
    }
}
