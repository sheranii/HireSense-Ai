import { fileURLToPath } from 'node:url'
import { expect, test, type Page } from '@playwright/test'

/**
 * End-to-end flow driven with real browser clicks and keyboard input.
 * Every test creates its own candidate and recruiter accounts through the UI.
 * Only the administrator account is taken from demo seed data
 * (SEED_DEMO_DATA=true), because public registration cannot create admins.
 */

const unique = `${Date.now().toString(36)}${Math.floor(Math.random() * 1000)}`
const password = 'Password123'
const candidateName = `E2E Candidate ${unique}`
const candidateEmail = `e2e.candidate.${unique}@example.com`
const recruiterName = `E2E Recruiter ${unique}`
const recruiterEmail = `e2e.recruiter.${unique}@example.com`
const companyName = `E2E Labs ${unique}`
const jobTitle = `E2E Backend Engineer ${unique}`
const adminEmail = process.env.E2E_ADMIN_EMAIL || 'admin@hiresense.dev'
const adminPassword = process.env.E2E_ADMIN_PASSWORD || 'Password123'
const resumeFile = fileURLToPath(new URL('./fixtures/sample-resume.docx', import.meta.url))

async function signOut(page: Page) {
  await page.getByRole('button', { name: 'Account menu' }).click()
  await page.getByRole('button', { name: 'Sign out' }).click()
  await expect(page).toHaveURL(/\/login/)
}

function nav(page: Page, name: string) {
  return page.getByRole('navigation', { name: 'Main navigation' }).getByRole('link', { name, exact: true })
}

async function signIn(page: Page, email: string, secret: string, useKeyboard = false) {
  await page.goto('/login')
  await page.locator('#email').fill(email)
  await page.locator('#password').fill(secret)
  if (useKeyboard) {
    await page.locator('#password').press('Enter')
  } else {
    await page.getByRole('button', { name: 'Sign in', exact: true }).click()
  }
  await expect(page).not.toHaveURL(/\/login/)
}

test.describe.serial('HireSense AI recruitment flow', () => {
  test('candidate registers through the registration form', async ({ page }) => {
    await page.goto('/register')
    await page.getByRole('radio', { name: /Candidate/ }).click()
    await page.locator('#fullName').fill(candidateName)
    await page.locator('#email').fill(candidateEmail)
    await page.locator('#password').fill(password)
    await page.getByRole('button', { name: 'Create candidate account' }).click()

    await expect(page).toHaveURL(/\/candidate$/)
    await expect(page.getByText('Resumes', { exact: true }).first()).toBeVisible()
    await signOut(page)
  })

  test('recruiter registers, creates a job with skills and publishes it', async ({ page }) => {
    await page.goto('/register')
    await page.getByRole('radio', { name: /Recruiter/ }).click()
    await page.locator('#fullName').fill(recruiterName)
    await page.locator('#companyName').fill(companyName)
    await page.locator('#email').fill(recruiterEmail)
    await page.locator('#password').fill(password)
    await page.getByRole('button', { name: 'Create recruiter account' }).click()

    await expect(page).toHaveURL(/\/recruiter$/)
    await nav(page, 'My jobs').click()
    await page.getByRole('link', { name: /Post a job/ }).first().click()
    await expect(page).toHaveURL(/\/recruiter\/jobs\/new$/)

    await page.locator('#j-title').fill(jobTitle)
    await page.locator('#j-company').fill(companyName)
    await page.locator('#j-location').fill('Remote')
    await page.locator('#j-desc').fill(
      'Build REST APIs with Java and Spring Boot for a hiring platform. Work with PostgreSQL, Docker and automated tests. ' +
        'You will design services, review code and improve reliability of the platform.',
    )

    await page.locator('#j-skill-name').fill('Java')
    await page.getByRole('button', { name: /Add skill/ }).click()
    await page.locator('#j-skill-name').fill('Docker')
    await page.getByRole('button', { name: /Add skill/ }).click()
    await page.getByRole('button', { name: /Create draft/ }).click()

    await expect(page).toHaveURL(/\/recruiter\/jobs\/[0-9a-f-]+\/edit$/)
    await nav(page, 'My jobs').click()
    await expect(page).toHaveURL(/\/recruiter\/jobs$/)
    const card = page.locator('.surface').filter({ hasText: jobTitle })
    await expect(card).toBeVisible()
    await card.getByRole('button', { name: 'Publish' }).click()
    await expect(card.getByText('Published', { exact: true })).toBeVisible()
    await signOut(page)
  })

  test('candidate signs in with the keyboard, uploads a resume with consent, analyzes it and applies', async ({ page }) => {
    await signIn(page, candidateEmail, password, true)
    await nav(page, 'Resumes').click()
    await expect(page).toHaveURL(/\/candidate\/resumes$/)

    const uploadButton = page.getByRole('button', { name: 'Upload', exact: true })
    await page.locator('input[type="file"]').setInputFiles(resumeFile)
    await expect(uploadButton).toBeDisabled()
    await page.getByRole('checkbox').check()
    await expect(uploadButton).toBeEnabled()
    await uploadButton.click()

    await expect(page.getByText('sample-resume.docx').first()).toBeVisible()
    const analyzeResponse = page.waitForResponse(
      (r) => /\/api\/v1\/resumes\/[^/]+\/analyze/.test(r.url()) && r.request().method() === 'POST',
    )
    await page.locator('.surface').filter({ hasText: 'sample-resume.docx' }).getByRole('button', { name: 'Analyze' }).click()
    expect((await analyzeResponse).ok()).toBeTruthy()

    await page.getByRole('link', { name: 'View analysis' }).first().click()
    await expect(page).toHaveURL(/\/candidate\/resumes\/[0-9a-f-]+$/)
    await expect(page.getByText(/ATS compatibility/i).first()).toBeVisible()
    await expect(page.getByText(/internal compatibility estimate/i).first()).toBeVisible()

    await nav(page, 'Find jobs').click()
    await page.getByRole('link', { name: new RegExp(jobTitle) }).click()
    await expect(page.getByRole('button', { name: /Apply now/ })).toBeVisible()
    await page.locator('#apply-cover').fill('I build Java and Spring Boot APIs and would like to join your team.')
    await page.getByRole('button', { name: /Apply now/ }).click()
    await expect(page).toHaveURL(/\/candidate\/applications\/[0-9a-f-]+$/)
    await expect(page.getByText('Application submitted').first()).toBeVisible()
    await signOut(page)
  })

  test('recruiter reviews the applicant, moves stages and schedules an interview', async ({ page }) => {
    await signIn(page, recruiterEmail, password)
    await nav(page, 'My jobs').click()
    const card = page.locator('.surface').filter({ hasText: jobTitle })
    await card.getByRole('link', { name: /Applicants/ }).click()

    await page.getByRole('link', { name: candidateName }).click()
    await expect(page.getByText('Match explanation')).toBeVisible()
    await expect(page.getByText(/human recruiter/i).first()).toBeVisible()

    await page.locator('#next-status').selectOption('UNDER_REVIEW')
    await page.locator('#status-note').fill('Reviewing the profile')
    await page.getByRole('button', { name: 'Update stage' }).click()
    await expect(page.getByText('Under review', { exact: true }).first()).toBeVisible()

    await page.locator('#next-status').selectOption('SHORTLISTED')
    await page.getByRole('button', { name: 'Update stage' }).click()
    await expect(page.getByText('Shortlisted', { exact: true }).first()).toBeVisible()

    await page.getByRole('button', { name: /Schedule interview/ }).first().click()
    await page.locator('#iv-when').fill('2027-02-10T10:00')
    await page.getByRole('button', { name: 'Schedule', exact: true }).click()
    await expect(page.getByText('Interview scheduled', { exact: true }).first()).toBeVisible()

    const completeButton = page.getByRole('button', { name: 'Complete', exact: true })
    await completeButton.first().click()
    await expect(page.getByText('Interview completed', { exact: true }).first()).toBeVisible()
    await signOut(page)
  })

  test('candidate generates interview questions and a skill gap from a target job', async ({ page }) => {
    await signIn(page, candidateEmail, password)
    await nav(page, 'Interview prep').click()

    const jobSelect = page.locator('#prep-job')
    const optionValue = await jobSelect.locator('option', { hasText: jobTitle }).first().getAttribute('value')
    expect(optionValue).toBeTruthy()
    await jobSelect.selectOption(optionValue!)
    const prepResponse = page.waitForResponse(
      (r) => r.url().includes('/api/v1/interview-prep/generate') && r.request().method() === 'POST',
    )
    await page.getByRole('button', { name: /Generate questions/ }).first().click()
    expect((await prepResponse).ok()).toBeTruthy()
    await expect(page.getByRole('button', { name: /Regenerate/ })).toBeVisible()

    await page.getByRole('tab', { name: /Skill gap & roadmap/ }).click()
    const gapResponse = page.waitForResponse((r) => r.url().includes('/api/v1/interview-prep/skill-gap'))
    await page.getByRole('button', { name: /Analyze skill gap/ }).first().click()
    expect((await gapResponse).ok()).toBeTruthy()
    await expect(page.getByText(/roadmap|missing/i).first()).toBeVisible()
    await signOut(page)
  })

  test('administrator signs in and reviews system overview and users', async ({ page }) => {
    await signIn(page, adminEmail, adminPassword)
    await expect(page).toHaveURL(/\/admin$/)
    await expect(page.getByText('System overview')).toBeVisible()
    await nav(page, 'Users').click()
    await expect(page).toHaveURL(/\/admin\/users$/)
    await page.locator('#u-q').fill(candidateEmail)
    await page.getByRole('button', { name: /Apply filters/ }).click()
    await expect(page.getByText(candidateEmail).first()).toBeVisible()
    await signOut(page)
  })

  test('candidate deletes the resume and its analysis data', async ({ page }) => {
    await signIn(page, candidateEmail, password)
    await nav(page, 'Resumes').click()
    await page.getByRole('button', { name: 'Delete sample-resume.docx' }).click()
    await page.getByRole('button', { name: 'Delete resume', exact: true }).click()
    await expect(page.getByText('No resumes yet')).toBeVisible()
    await signOut(page)
  })
})
