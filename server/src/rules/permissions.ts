import type { Role } from './model.js';

// Who may do what (PRD section 8). Must match Permissions.kt and shared/fixtures/permissions.json.

export const ACTIONS = [
  'DELETE_MESS',
  'TRANSFER_OWNERSHIP',
  'SET_ROLE',
  'REMOVE_MEMBER',
  'REOPEN_MONTH',
  'INVITE',
  'ADD_MEMBER_WITHOUT_APP',
  'RENAME_MEMBER',
  'EDIT_SETTINGS',
  'EDIT_MEAL_TYPES',
  'SET_ANY_MEAL',
  'SET_MEAL_AFTER_CUTOFF',
  'ADD_COST',
  'ADD_DEPOSIT',
  'APPROVE',
  'EDIT_ANY_ENTRY',
  'SET_DUTY',
  'CLOSE_MONTH',
  'SET_OWN_MEAL',
  'SET_OWN_DEFAULT',
  'SUBMIT_COST',
  'SUBMIT_DEPOSIT',
  'EDIT_OWN_PENDING',
  'VIEW',
  'LEAVE_MESS',
] as const;
export type Action = (typeof ACTIONS)[number];

export const ROLES: readonly Role[] = ['OWNER', 'MANAGER', 'MEMBER'];

const OWNER_ONLY: readonly Action[] = [
  'DELETE_MESS',
  'TRANSFER_OWNERSHIP',
  'SET_ROLE',
  'REMOVE_MEMBER',
  'REOPEN_MONTH',
];
const MANAGERS: readonly Action[] = [
  'INVITE',
  'ADD_MEMBER_WITHOUT_APP',
  'RENAME_MEMBER',
  'EDIT_SETTINGS',
  'EDIT_MEAL_TYPES',
  'SET_ANY_MEAL',
  'SET_MEAL_AFTER_CUTOFF',
  'ADD_COST',
  'ADD_DEPOSIT',
  'APPROVE',
  'EDIT_ANY_ENTRY',
  'SET_DUTY',
  'CLOSE_MONTH',
];
const EVERYONE: readonly Action[] = [
  'SET_OWN_MEAL',
  'SET_OWN_DEFAULT',
  'SUBMIT_COST',
  'SUBMIT_DEPOSIT',
  'EDIT_OWN_PENDING',
  'VIEW',
];

export function can(role: Role, action: Action): boolean {
  if (EVERYONE.includes(action)) return true;
  if (action === 'LEAVE_MESS') return role !== 'OWNER'; // the owner transfers ownership first
  if (MANAGERS.includes(action)) return role === 'OWNER' || role === 'MANAGER';
  if (OWNER_ONLY.includes(action)) return role === 'OWNER';
  return false;
}
