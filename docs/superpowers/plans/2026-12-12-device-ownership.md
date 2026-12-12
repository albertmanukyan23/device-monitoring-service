# Device Ownership Implementation Plan

**Goal:** A user sees and changes only their own devices and the rules and alerts of those devices; anything else
answers 404 (not 403, so ids of others are not revealed).

**Architecture:** The OAuth2 resource server already validates the token and keeps it in the `SecurityContext`; its
`sub` is the user id. One bean `service/CurrentUser` returns that id. Services call `currentUser.id()` where they filter
by owner; controllers and service signatures stay as they were. Ownership is part of the same repository query.

## Constraints

- No custom JWT filter, no argument resolver, no `userId` parameters in controllers or service signatures.
- Non-numeric `sub` → 401 `INVALID_TOKEN_SUBJECT`; unknown user → 404 / empty lists (create device → 401).
- Lock order unchanged: device `FOR UPDATE` filters by `manager_id` on the same table; a rule is locked alone by id
  and its owner checked right after (`Device.isManagedBy`), because a joined `FOR UPDATE` would lock the device row too.

## Task 1: Remove the first attempt

- Delete `config/CurrentUserId`, `config/CurrentUserIdArgumentResolver`, `config/WebConfig`, `dto/request/AlertFilter`
  and the `SpringDocUtils` block in `OpenApiConfig`.
- Controllers back to their previous signatures (no user parameter; `DeviceController.create` no longer needs `Jwt`).

## Task 2: Current user and ownership

- `service/CurrentUser` (`@Component`): `public Long id()` reads `JwtAuthenticationToken` subject from
  `SecurityContextHolder`; `NumberFormatException` → `UnauthorizedException(INVALID_TOKEN_SUBJECT)`.
- `DeviceService`: `create` uses `userService.findUser(currentUser.id())`; `get`, `list`, `update`, `activate`,
  `deactivate`, `findOwnedDevice(id)` use `findByIdAndManagerId`, `findByManagerId`, `findForUpdateByIdAndManagerId`.
- `AlertRuleService`: `create` → `deviceService.findOwnedDevice`; `get` → `findByIdAndDeviceManagerId`; `list` →
  `findByDeviceManagerId` / `findByDeviceIdAndDeviceManagerId`; `update`/`delete` → `findOwnedRuleForUpdate`.
- `AlertService`: `get` → `findByIdAndDeviceManagerId`; `list` always starts from `ownedBy(currentUser.id())`.

## Task 3: Tests

- Controller tests: `@BeforeEach` saves `currentUser`; fixtures belong to it; `.with(jwt())` → `.with(ownerToken())`.
- New: `DeviceControllerTest.foreignDevice_returns404` (GET, PUT, activate, deactivate) and
  `list_returnsOnlyOwnDevices`; `AlertRuleControllerTest.foreignRule_returns404` (GET, PUT, DELETE),
  `create_forForeignDevice_returns404`, `list_byForeignDevice_returnsEmptyPage`;
  `AlertControllerTest.get_foreignAlert_returns404`, `list_returnsOnlyOwnAlerts`.
- Service unit tests mock `CurrentUser`.

## Task 4: Docs and verification

- `CLAUDE.md`, `.claude/rules/*.md`, `docs/readme-notes.md`: ownership rule, `CurrentUser`, owner token in tests.
- `./gradlew clean build` green. Stop for review.
