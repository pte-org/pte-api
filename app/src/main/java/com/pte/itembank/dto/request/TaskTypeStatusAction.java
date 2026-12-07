package com.pte.itembank.dto.request;

/** Approval transitions of a task type; REACTIVATE puts a retired one back in use. */
public enum TaskTypeStatusAction {
    SUBMIT_APPROVAL, APPROVE, RETIRE, REACTIVATE
}
