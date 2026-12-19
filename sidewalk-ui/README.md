# Sidewalk UI source
Source of the atlas interface published at `gh-pages:sidewalk/index.html` and `gh-pages:sidewalk/map.js`. The existing Leaflet, base.js, data indexes, PNGs and packed data remain in the Pages deployment; this directory does not regenerate any routing data. The UI uses relative paths and is deployed on top of the existing atlas.
 
Regression check: `node sidewalk-ui/test/click-selection.cjs`. The click fix keeps the 18 px screen-space search radius with a minimum of 12 ground metres when zoomed in. Restricted-site selection and the explicit cross-profile rematch radius are unchanged. A different click directly selects a new sample; clicking the pinned marker releases it.
