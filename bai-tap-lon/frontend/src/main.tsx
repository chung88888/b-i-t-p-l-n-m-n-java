import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { BrowserRouter } from 'react-router-dom'
import { SessionProvider } from './contexts/SessionContext'
import { AppRoutes } from './routes/AppRoutes'
import './styles/main.css'

const root = document.getElementById('root')
if (!root) throw new Error('Missing React root element')

createRoot(root).render(
  <StrictMode>
    <BrowserRouter>
      <SessionProvider><AppRoutes /></SessionProvider>
    </BrowserRouter>
  </StrictMode>,
)
