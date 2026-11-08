package com.gestionesteticaintegral.bookings.dto;

import com.gestionesteticaintegral.domain.AgendaDefinition;
import java.time.*;
import com.gestionesteticaintegral.domain.*;
import com.gestionesteticaintegral.repository.*;
import com.gestionesteticaintegral.shared.exception.*;

public record AgendaSnapshot(long version, AgendaDefinition definition) { }
