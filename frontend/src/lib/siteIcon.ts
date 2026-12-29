import { divIcon } from 'leaflet'

// Drawn with CSS, because Leaflet's default pin images break in bundled apps
export const siteIcon = divIcon({ className: 'site-pin', iconSize: [18, 18] })
