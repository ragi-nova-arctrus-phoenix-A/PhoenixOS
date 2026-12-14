# PhoenixOS branding assets

The supplied phoenix artwork is committed as the source for the app's launcher and in-app identity.

- `app/src/main/res/drawable-nodpi/phoenixos_brand_art.jpg`: shared in-app emblem asset.
- `app/src/main/res/mipmap-nodpi/ic_launcher.jpg`: launcher fallback icon.
- `app/src/main/res/mipmap-nodpi/ic_launcher_round.jpg`: round launcher fallback icon.
- `app/src/main/res/mipmap-anydpi-v26/ic_launcher.xml` and `ic_launcher_round.xml`: adaptive launcher resources.
- `app/src/main/res/drawable/phoenix_icon_foreground.xml`: adaptive foreground now uses the supplied artwork.

The manifest already references `@mipmap/ic_launcher` and `@mipmap/ic_launcher_round`. Keep these resource names stable.

The image was downscaled to 256 × 256 for this first committed asset pass. Replace it only with a higher-resolution export of the same user-supplied artwork, not a newly generated substitute. The artwork must remain bundled locally; do not fetch it at runtime.
