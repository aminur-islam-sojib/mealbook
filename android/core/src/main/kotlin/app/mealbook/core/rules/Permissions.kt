package app.mealbook.core.rules

import app.mealbook.core.model.Role

// Who may do what (PRD section 8). Must match server/src/rules/permissions.ts
// and shared/fixtures/permissions.json.

enum class Action {
    DELETE_MESS, TRANSFER_OWNERSHIP, SET_ROLE, REMOVE_MEMBER, REOPEN_MONTH,
    INVITE, ADD_MEMBER_WITHOUT_APP, RENAME_MEMBER, EDIT_SETTINGS, EDIT_MEAL_TYPES,
    SET_ANY_MEAL, SET_MEAL_AFTER_CUTOFF, ADD_COST, ADD_DEPOSIT, APPROVE,
    EDIT_ANY_ENTRY, SET_DUTY, CLOSE_MONTH,
    SET_OWN_MEAL, SET_OWN_DEFAULT, SUBMIT_COST, SUBMIT_DEPOSIT, EDIT_OWN_PENDING, VIEW,
    LEAVE_MESS,
}

object Permissions {
    private val ownerOnly = setOf(
        Action.DELETE_MESS, Action.TRANSFER_OWNERSHIP, Action.SET_ROLE, Action.REMOVE_MEMBER, Action.REOPEN_MONTH,
    )
    private val managers = setOf(
        Action.INVITE, Action.ADD_MEMBER_WITHOUT_APP, Action.RENAME_MEMBER, Action.EDIT_SETTINGS,
        Action.EDIT_MEAL_TYPES, Action.SET_ANY_MEAL, Action.SET_MEAL_AFTER_CUTOFF, Action.ADD_COST,
        Action.ADD_DEPOSIT, Action.APPROVE, Action.EDIT_ANY_ENTRY, Action.SET_DUTY, Action.CLOSE_MONTH,
    )
    private val everyone = setOf(
        Action.SET_OWN_MEAL, Action.SET_OWN_DEFAULT, Action.SUBMIT_COST, Action.SUBMIT_DEPOSIT,
        Action.EDIT_OWN_PENDING, Action.VIEW,
    )

    fun can(role: Role, action: Action): Boolean = when (action) {
        in everyone -> true
        Action.LEAVE_MESS -> role != Role.OWNER // the owner transfers ownership first
        in managers -> role == Role.OWNER || role == Role.MANAGER
        in ownerOnly -> role == Role.OWNER
        else -> false
    }
}

fun Role.can(action: Action): Boolean = Permissions.can(this, action)
