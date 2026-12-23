package com.finbooks.team;

import java.util.List;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;

/**
 * /api/team. Reading the member list is open to every member; everything else is ADMIN only.
 * Those rules are in SecurityConfig, in one place, not on these methods.
 */
@RestController
@RequestMapping("/api/team")
public class TeamController {

    private final TeamService teamService;

    public TeamController(TeamService teamService) {
        this.teamService = teamService;
    }

    @GetMapping("/members")
    public List<TeamMemberResponse> members() {
        return teamService.listMembers();
    }

    @PutMapping("/members/{id}/role")
    public TeamMemberResponse changeRole(@PathVariable Long id, @Valid @RequestBody RoleChangeRequest request) {
        return teamService.changeRole(id, request.role());
    }

    @DeleteMapping("/members/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void remove(@PathVariable Long id) {
        teamService.removeMember(id);
    }

    @GetMapping("/invitations")
    public List<InvitationResponse> invitations() {
        return teamService.listInvitations();
    }

    @PostMapping("/invitations")
    @ResponseStatus(HttpStatus.CREATED)
    public InvitationResponse invite(@Valid @RequestBody InvitationRequest request) {
        return teamService.invite(request);
    }

    @PostMapping("/invitations/{id}/link")
    public InvitationResponse newLink(@PathVariable Long id) {
        return teamService.newLink(id);
    }

    @DeleteMapping("/invitations/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancel(@PathVariable Long id) {
        teamService.cancelInvitation(id);
    }
}
