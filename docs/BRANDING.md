# PhoenixOS branding assets

The repository currently contains an earlier phoenix concept artwork, not the exact purple phoenix image the user later supplied as the final launcher-icon reference.

- `app/src/main/res/drawable-nodpi/phoenixos_brand_art.jpg`: current in-app emblem placeholder.
- `app/src/main/res/mipmap-nodpi/ic_launcher.jpg`: current launcher fallback.
- `app/src/main/res/mipmap-nodpi/ic_launcher_round.jpg`: current round launcher fallback.
- `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml`: adaptive launcher resources.
- `app/src/main/res/drawable/phoenix_icon_foreground.xml`: adaptive foreground resource.

Keep the manifest resource names stable. Do not describe the current artwork as the final user-supplied purple icon, and do not generate or substitute a new design. The exact purple source image supplied on 2026-12-17 is not present in the repository or recoverable from the earlier attachment reference; it must be re-uploaded before the final icon pass.

The final artwork must be committed locally, used consistently for the in-app emblem and adaptive/round launcher icons, and verified as the installed icon on a target device. Never fetch brand artwork at runtime.
