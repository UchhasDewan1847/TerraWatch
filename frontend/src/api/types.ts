export type Role = 'SUPERVISOR' | 'SAFETY_MANAGER' | 'COMPANY_ADMIN' | 'PLATFORM_ADMIN'

export interface User {
  id: number
  fullName: string
  email: string
  role: Role
}

export interface Session {
  accessToken: string
  user: User
  companyId: number
  companyName: string
}

export interface Earthquake {
  id: number
  magnitude: number | null
  place: string | null
  depthKm: number | null
  latitude: number
  longitude: number
  occurredAt: string
}

export interface Page<T> {
  content: T[]
  page: { size: number; number: number; totalElements: number; totalPages: number }
}

export type HeatLevel = 'LOW' | 'CAUTION' | 'EXTREME_CAUTION' | 'DANGER' | 'EXTREME_DANGER'

export interface HourlyRisk {
  hour: string
  temperatureC: number
  humidity: number
  heatIndexC: number
  level: HeatLevel
}

export interface Alert {
  id: number
  siteId: number
  siteName: string
  timezone: string
  state: 'OPEN' | 'NOTIFIED' | 'ESCALATED' | 'ACKNOWLEDGED' | 'CLOSED'
  level: HeatLevel
  peakHeatIndexC: number
  startsAt: string
  endsAt: string
  acknowledgedByName: string | null
  acknowledgedAt: string | null
  closeReason: 'CONFIRMED' | 'UNCONFIRMED' | 'RISK_PASSED' | 'SITE_DELETED' | null
}

export interface AlertEvent {
  type: 'OPENED' | 'LEVEL_RAISED' | 'NOTIFIED' | 'ESCALATED' | 'NOBODY_LEFT' | 'ACKNOWLEDGED' | 'CLOSED'
  userName: string | null
  createdAt: string
}

export interface Site {
  id: number
  name: string
  latitude: number
  longitude: number
  timezone: string
  alertLevel: HeatLevel
  contacts: User[]
}

export interface SiteInput {
  name: string
  latitude: number
  longitude: number
  timezone: string
  alertLevel: HeatLevel
  contactIds: number[]
}

export interface RegisterInput {
  companyName: string
  country: string
  fullName: string
  email: string
  password: string
}

export interface CreateUserInput {
  email: string
  fullName: string
  password: string
  role: Role
}

export type ImportType = 'SITES' | 'INCIDENTS'

export interface DataImport {
  id: number
  type: ImportType
  fileName: string
  createdAt: string
  status: 'WAITING' | 'RUNNING' | 'COMPLETED' | 'FAILED'
  added: number
  alreadyThere: number
  rejected: number
}

export interface RowError {
  line: number
  reason: string
}

export interface SiteReport {
  siteId: number
  siteName: string
  knownHours: number
  hotHours: number
  hottestC: number | null
  alerts: number
  confirmed: number
  unconfirmed: number
  avgMinutesToConfirm: number | null
  incidents: number
  incidentsInHeat: number
  lostDays: number
}

export interface Report {
  month: string
  calculatedAt: string
  sites: SiteReport[]
}

/** What the earthquake topic sends. News means it has just happened. */
export interface EarthquakeUpdate {
  earthquake: Earthquake
  news: boolean
}

export interface ChatMessage {
  id: string
  /** Chosen by the sender, so sending again after a lost answer stores it only once */
  clientId: string
  userId: number
  userName: string
  text: string
  sentAt: string
}

/** What a chat topic sends: either a message or who is typing. */
export interface ChatUpdate {
  message: ChatMessage | null
  typing: { userId: number; userName: string } | null
}

/** A message for the team. The fixed text is used unless AI wrote a better one that passed the checks. */
export interface AlertMessage {
  english: string
  bangla: string
  writtenByAi: boolean
}

export interface AnswerSource {
  title: string
  section: string
  url: string
  text: string
}

export interface Answer {
  status: 'ANSWERED' | 'NOT_COVERED' | 'SECTIONS_ONLY'
  text: string | null
  sources: AnswerSource[]
}

export interface PredictedHour {
  time: string
  temperature: number
  /** The real value is between low and high in about 8 of 10 hours */
  low: number
  high: number
  yesterday: number
}

export interface Prediction {
  hours: PredictedHour[]
  problem: string | null
  /** Average errors in °C over a year that the model had not seen */
  test: { days: number; model: number; yesterday: number; usual: number; insideRange: number } | null
  /** The same for real predictions of the last 30 days */
  real: { hours: number; model: number; yesterday: number } | null
}
