# Official brand assets

`fittrack-logo.png` is the official supplied logo, imported directly by `BrandLogo.vue` in the shared header (including authenticated shell) and the login hero. Its file content is unchanged; only the accidental double `.png.png` extension was corrected.

CSS preserves the original aspect ratio with `height: auto` and responsive width limits. The header uses a dark container to keep the white lettering readable in light mode. No filters, recoloring, cropping or redrawing are applied.

Optional licensed gym photograph: `src/assets/brand/gym-background.webp`. Login automatically uses it under the dark violet overlay after restarting Vite; without it, the CSS composition remains.
