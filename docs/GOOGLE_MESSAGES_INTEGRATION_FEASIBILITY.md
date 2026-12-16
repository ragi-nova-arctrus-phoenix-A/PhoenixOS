# Google Messages / Android Messages integration feasibility

**Status: SMS/MMS access is technically possible only within Android's default-handler and distribution-policy constraints. RCS history/sending is not a supported third-party app capability on ordinary retail devices.**

## Executive decision

PhoenixOS must not claim complete Google Messages access or RCS support.

Android exposes an SMS/MMS Telephony provider, but Google Play restricts access to sensitive SMS permissions: an app generally must be the user's default SMS handler unless it qualifies for a documented exception. Android's Telephony documentation also distinguishes default-SMS-app privileges from the limited SMS_RECEIVED broadcast available to other apps. That broadcast is not a substitute for complete history access.

RCS is more restricted. Android's IMS single-registration APIs require privileged/system-app status and carrier/OEM support; the relevant permissions are not available to an ordinary third-party app. The GSMA RCS Device API also describes service API access as restricted to authorized RCS extensions through OEM signing/system placement or an agreement between the mobile network operator and OEM.

Therefore, implement only a clearly scoped SMS/MMS path if the product is willing and eligible to become a fully functional default SMS app, or if a specific Play policy exception applies. Keep RCS explicitly unsupported unless a device/OEM/carrier partnership provides an authorized API.

## SMS/MMS technical facts

- Android's Telephony provider contains SMS and MMS data.
- Only the selected default SMS app can write to the SMS provider and receive the SMS_DELIVER and WAP_PUSH_DELIVER broadcasts.
- A non-default app may receive SMS_RECEIVED broadcasts for limited use cases, but this does not provide the default handler's full message lifecycle or reliable complete-history sync.
- Google Play requires apps seeking sensitive SMS access to be the default handler for the relevant core function unless an approved exception applies.
- A default SMS handler must implement the required messaging components and core functionality; the user must grant the role through the Android role-selection flow before associated permissions are requested.
- Android 10+ exposes the SMS role through RoleManager.ROLE_SMS; availability must be checked at runtime rather than assumed.

## RCS limitations

- Android 12's IMS single-registration model exposes RCS service surfaces intended for the user-selected RCS messaging app and carrier/OEM telephony stack.
- The AOSP documentation states that PERFORM_IMS_SINGLE_REGISTRATION requires the app to be privileged/preinstalled and set as the default SMS role. ACCESS_RCS_USER_CAPABILITY_EXCHANGE is also restricted to privileged apps in supported roles.
- These permissions are not grantable to an ordinary third-party APK on a retail phone.
- The GSMA RCS Device API's service APIs are access-controlled for authorized RCS extensions, such as OEM-signed/system-installed integrations or arrangements agreed with the MNO and OEM.
- Do not use hidden APIs, reflection, private Google Messages databases, accessibility scraping, or notification text as a purported complete RCS integration. Those approaches are unsupported, fragile, and may expose sensitive content without a reliable provenance model.

## Product decision for PhoenixOS

1. **Do not request the SMS role merely to read conversations.** Becoming the default SMS handler is a product-level commitment: PhoenixOS would need to function as a real messaging app, support core SMS/MMS flows, provide the required handlers, and satisfy Play policy and privacy disclosures.
2. If PhoenixOS remains an AI companion/archive rather than a messaging replacement, investigate only documented policy exceptions or an explicit user-driven import format. Do not assume an exception applies.
3. Keep SMS and MMS source provenance, consent, revocation and deletion separate from other imports.
4. Do not claim RCS support or RCS history access. A notification preview, if ever considered, must be labelled as an incomplete notification-derived preview and not as archived RCS history.
5. Keep message sending disabled unless PhoenixOS is the user's chosen messaging handler and a separate explicit send-confirmation flow is implemented.
6. Test on physical devices and carriers; Telephony features are not available on every Android-powered device.

## Current scope decision

- No SMS permissions, default-SMS-role declaration, RCS APIs, hidden API calls, notification scraping, or messaging replacement behavior has been added.
- The current app remains an archive/intelligence companion, not a default SMS app.
- RCS is not part of the supported integration scope without an authorized OEM/carrier partnership.
- Revisit SMS/MMS only after a product decision on default-handler responsibilities or a documented policy exception.

## Official references

- [Android: Permissions used only in default handlers](https://developer.android.com/guide/topics/permissions/default-handlers) — Play distribution restrictions, default-handler requirements and user consent.
- [Android Telephony API](https://developer.android.com/reference/android/provider/Telephony) — SMS/MMS provider and default SMS app behavior.
- [Android RoleManager](https://developer.android.com/reference/android/app/role/RoleManager) — availability and user grant flow for the SMS role.
- [AOSP: IMS single registration](https://source.android.com/docs/core/connect/ims-single-registration) — RCS API surfaces and privileged permission requirements.
- [GSMA RCS Device API specification](https://www.gsma.com/solutions-and-impact/technologies/networks/wp-content/uploads/2019/09/RCS_Device_API_1-5-spec-V2-0.pdf) — service API access control and authorized RCS extension model.

## Google Play policy gate for direct SMS permissions

The current PhoenixOS product purpose is an archive and local intelligence companion, not a replacement SMS client. Google Play's current SMS/Call Log policy requires the app to be the actively selected default SMS/Phone/Assistant handler before requesting the corresponding restricted permissions, except for narrowly defined, reviewed exceptions. A default SMS handler must implement the actual messaging function and provide the required privacy disclosures.

More importantly for PhoenixOS, the policy's invalid-use-case list explicitly includes **social graph and personality profiling**. PhoenixOS must not request broad SMS permissions to feed message history into relationship inference, personality/communication profiling, or similar intelligence features under the current product design. A user consent dialog does not override this policy restriction. Do not add READ_SMS, RECEIVE_SMS, RECEIVE_MMS, SEND_SMS or related manifest permissions as a shortcut.

Current supported path remains user-selected SMS Backup & Restore XML snapshot import. It is not live inbox access, does not use restricted SMS permissions, and does not include MMS or RCS. Revisit direct SMS only after a formal product redesign and written policy review; RCS still requires authorized privileged/OEM/carrier integration and is not unlocked by SMS permissions.

Official policy: https://support.google.com/googleplay/android-developer/answer/10208820 (see permitted uses and invalid use cases); Android default-handler requirements: https://developer.android.com/guide/topics/permissions/default-handlers.
