import 'leaflet/dist/leaflet.css'
import type { ReactNode } from 'react'
import { MapContainer, TileLayer } from 'react-leaflet'

interface Props {
  center: [number, number]
  zoom: number
  children: ReactNode
}

export function BaseMap({ center, zoom, children }: Props) {
  return (
    <MapContainer center={center} zoom={zoom} minZoom={2} worldCopyJump className="map">
      <TileLayer
        url="https://tile.openstreetmap.org/{z}/{x}/{y}.png"
        attribution='&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors'
      />
      {children}
    </MapContainer>
  )
}
