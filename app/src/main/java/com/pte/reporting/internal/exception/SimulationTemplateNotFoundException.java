package com.pte.reporting.internal.exception;

import com.pte.reporting.internal.constant.ReportingConstants;
import com.pte.shared.exception.DomainException;
import org.springframework.http.HttpStatus;

/** The simulator only reads platform templates; a Host's template answers 404 so its existence does not leak. */
public class SimulationTemplateNotFoundException extends DomainException {

    public SimulationTemplateNotFoundException() {
        super(HttpStatus.NOT_FOUND, ReportingConstants.SIMULATION_TEMPLATE_NOT_FOUND);
    }
}
