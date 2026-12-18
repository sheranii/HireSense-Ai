/**
 * Capture documentation screenshots from the running stack with real browser clicks.
 * Requirements: fresh database with SEED_DEMO_DATA=true and demo API seed (resume + application).
 * Usage: node e2e/capture-screenshots.mjs
 */
import { chromium } from '@playwright/test'
import fs from 'node:fs'
import path from 'node:path'

const base = process.env.E2E_BASE_URL || 'http://127.0.0.1:5173'
const out = path.resolve(process.cwd(), '..', 'docs', 'screenshots')
fs.mkdirSync(out, { recursive: true })
const viewport = { width: 1440, height: 900 }

const browser = await chromium.launch({ channel: process.env.PW_CHANNEL || undefined })
const context = await browser.newContext({ viewport, deviceScaleFactor: 1 })
const page = await context.newPage()

async function shot(name) {
  await page.waitForFunction(() => !document.querySelector('[role="status"], [role="alert"]'), null, { timeout: 7000 }).catch(() => undefined)
  await page.waitForTimeout(500)
  await page.screenshot({ path: path.join(out, `${name}.png`) })
  console.log('saved', name)
}

async function signIn(email, password) {
  await page.goto(`${base}/login`, { waitUntil: 'networkidle' })
  await page.locator('#email').fill(email)
  await page.locator('#password').fill(password)
  await page.getByRole('button', { name: 'Sign in', exact: true }).click()
  await page.waitForURL((u) => !u.pathname.startsWith('/login'))
  await page.waitForLoadState('networkidle')
}

async function signOut() {
  await page.getByRole('button', { name: 'Account menu' }).click()
  await page.getByRole('button', { name: 'Sign out' }).click()
  await page.waitForURL(/\/login/)
}

async function nav(name) {
  await page.getByRole('navigation', { name: 'Main navigation' }).getByRole('link', { name, exact: true }).click()
  await page.waitForLoadState('networkidle')
}

await page.goto(base, { waitUntil: 'networkidle' })
await shot('landing')

await signIn('candidate@hiresense.dev', 'Password123')
await shot('candidate-dashboard')

await nav('Resumes')
await shot('candidate-resumes')

await page.getByRole('link', { name: /Maya.*Resume|Resume.*docx/i }).first().click().catch(async () => {
  await page.getByRole('link', { name: 'View analysis' }).first().click()
})
await page.waitForLoadState('networkidle')
await shot('candidate-resume-analysis')

await nav('Find jobs')
const jobCard = page.locator('a.surface').filter({ hasText: /Junior ML Engineer/ }).first()
if (await jobCard.count()) await jobCard.click()
else await page.locator('a.surface').first().click()
await page.waitForLoadState('networkidle')
await shot('candidate-job-match')

await nav('Interview prep')
const jobSelect = page.locator('#prep-job')
const optionTexts = await jobSelect.locator('option').evaluateAll((els) => els.map((e) => ({ value: e.value, text: e.textContent || '' })))
const target = optionTexts.find((o) => o.text.includes('Junior ML Engineer')) || optionTexts[optionTexts.length - 1]
if (target?.value) {
  await jobSelect.selectOption(target.value)
  const topGenerate = page.getByRole('button', { name: /Generate questions/ }).first()
  await topGenerate.waitFor()
  await page.waitForFunction(() => {
    const buttons = Array.from(document.querySelectorAll('button'))
    const generate = buttons.find((b) => (b.textContent || '').includes('Generate questions'))
    return !!generate && !generate.disabled
  })
  const generated = page.waitForResponse((r) => r.url().includes('/interview-prep/generate') && r.request().method() === 'POST')
  await topGenerate.click()
  await generated
  await page.getByRole('button', { name: /Regenerate/ }).waitFor()
}
await shot('candidate-interview-prep')
await signOut()

await signIn('recruiter@hiresense.dev', 'Password123')
await shot('recruiter-dashboard')

await page.locator('a[href^="/recruiter/applications/"]').first().click().catch(async () => {
  await nav('My jobs')
  await page.getByRole('link', { name: /Applicants/ }).first().click()
  await page.getByRole('link', { name: /Review application/ }).first().click()
})
await page.waitForLoadState('networkidle')
await shot('recruiter-application-review')
await signOut()

await signIn('admin@hiresense.dev', 'Password123')
await shot('admin-overview')
await nav('Users')
await shot('admin-users')
await signOut()

await browser.close()
console.log('done')
