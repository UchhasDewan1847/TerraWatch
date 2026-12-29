import { lazy } from 'react'

// Loaded when somebody opens them, so the first page comes faster
export const AskPage = lazy(() => import('./AskPage').then((file) => ({ default: file.AskPage })))
export const ImportPage = lazy(() => import('./ImportPage').then((file) => ({ default: file.ImportPage })))
export const PredictionPage = lazy(() => import('./PredictionPage').then((file) => ({ default: file.PredictionPage })))
export const ReportsPage = lazy(() => import('./ReportsPage').then((file) => ({ default: file.ReportsPage })))
export const TeamPage = lazy(() => import('./TeamPage').then((file) => ({ default: file.TeamPage })))
