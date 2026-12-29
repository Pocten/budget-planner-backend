package cz.cvut.fel.budgetplannerbackend.service;

import cz.cvut.fel.budgetplannerbackend.dto.InviteLinkDto;


public interface InviteLinkService {

    InviteLinkDto createInviteLink(InviteLinkDto inviteLinkDto);

    void checkAndRefreshLinks();

    void activateLink(Long dashboardId, String link);

    void deactivateLink(Long dashboardId, String link);

    boolean useInviteLink(String link, Long userId);
}


