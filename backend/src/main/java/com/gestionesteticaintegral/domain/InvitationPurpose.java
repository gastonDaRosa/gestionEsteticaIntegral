package com.gestionesteticaintegral.domain;

import java.time.Duration;

public enum InvitationPurpose {
    INVITATION(Duration.ofHours(24)),
    EMAIL_CHANGE(Duration.ofHours(24)),
    PASSWORD_RESET(Duration.ofHours(1)),
    EMAIL_VERIFICATION(Duration.ofHours(24));
    private final Duration validity;

    private InvitationPurpose(Duration validity){
        this.validity=validity;
     }

     public Duration validity(){
        return validity;
     }
}
