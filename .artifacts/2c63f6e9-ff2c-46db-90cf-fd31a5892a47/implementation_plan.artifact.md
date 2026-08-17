# Fix VPN DNS routing and App Blocking reliability

This plan addresses two issues:
1. **VPN blocking all traffic**: Non-blocked domains fail to load because the DNS handling is synchronous and potentially misconfigured (same IP for interface and DNS server).
2. **App blocking not working**: Apps can still be opened even when blocked, likely due to missing initialization, inactive schedules, or event detection gaps.

## Proposed Changes

### VPN Service Component

#### [MODIFY] [WebBlockerVpnService.kt](file:///C:/Users/PC/AndroidStudioProjects/Zeng/app/src/main/java/com/example/zeng/service/WebBlockerVpnService.kt)
- **Make DNS handling concurrent**: Launch a new coroutine for each DNS packet to prevent a single slow upstream query from blocking all other traffic.
- **Separate IP addresses**: Use `10.0.0.1` for the VPN interface and `10.0.0.2` for the virtual DNS server to avoid routing ambiguity.
- **Add IPv6 Support**: Configure an IPv6 address (`fd00:1:2:3::1`), DNS server (`fd00:1:2:3::2`), and route to handle modern network traffic correctly.
- **Improve Reliability**: Try multiple upstream DNS providers (Google 8.8.8.8 and Cloudflare 1.1.1.1) to ensure resolution works even if one is restricted.

### App Blocking Component

#### [MODIFY] [AppBlockerAccessibilityService.kt](file:///C:/Users/PC/AndroidStudioProjects/Zeng/app/src/main/java/com/example/zeng/service/AppBlockerAccessibilityService.kt)
- **Improve detection**: Ensure the service checks for both `TYPE_WINDOW_STATE_CHANGED` and potentially `TYPE_WINDOWS_CHANGED` to catch app launches more reliably.
- **Robustness**: Add logs (optional) or better null handling for package names.

#### [MODIFY] [BlockRulesRepository.kt](file:///C:/Users/PC/AndroidStudioProjects/Zeng/app/src/main/java/com/example/zeng/service/BlockRulesRepository.kt)
- **Clarify logic**: Ensure that if an app is blocked, it is blocked correctly according to the current state.
- **Fix potential sync issues**: Ensure the cache is always fresh.

## Verification Plan

### Automated Tests
- N/A (Manual verification on device is preferred for VPN/Accessibility services)

### Manual Verification
1. **VPN Test**:
   - Enable VPN.
   - Try accessing a non-blocked website (e.g., `google.com`). It should load immediately.
   - Try accessing a blocked website (e.g., `facebook.com` if blocked). It should fail with NXDOMAIN.
2. **App Block Test**:
   - Block an app (e.g., Chrome).
   - Try opening the app. It should be immediately covered by the Zeng block screen.
   - Verify that this works both with "Block Now" toggled on and during a scheduled block time.
