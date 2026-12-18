import * as React from 'react'

type Theme = 'dark' | 'light'

interface ThemeApi {
  theme: Theme
  toggle: () => void
  setTheme: (theme: Theme) => void
}

const ThemeContext = React.createContext<ThemeApi | null>(null)

export function ThemeProvider({ children }: { children: React.ReactNode }) {
  const [theme, setThemeState] = React.useState<Theme>(() => {
    try {
      return localStorage.getItem('hs_theme') === 'light' ? 'light' : 'dark'
    } catch {
      return 'dark'
    }
  })

  React.useEffect(() => {
    document.documentElement.classList.toggle('dark', theme === 'dark')
    document.documentElement.style.colorScheme = theme
    try {
      localStorage.setItem('hs_theme', theme)
    } catch {
      // storage unavailable
    }
  }, [theme])

  const api = React.useMemo<ThemeApi>(() => ({
    theme,
    toggle: () => setThemeState((t) => (t === 'dark' ? 'light' : 'dark')),
    setTheme: setThemeState,
  }), [theme])

  return <ThemeContext.Provider value={api}>{children}</ThemeContext.Provider>
}

export function useTheme(): ThemeApi {
  const ctx = React.useContext(ThemeContext)
  if (!ctx) throw new Error('useTheme must be used inside ThemeProvider')
  return ctx
}
