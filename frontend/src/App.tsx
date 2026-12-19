import { Navigate, Route, Routes } from 'react-router-dom'
import { ProtectedRoute } from '@/components/ProtectedRoute'
import { AppShell } from '@/components/layout/AppShell'
import { ServerWakeBanner } from '@/components/ServerWakeBanner'
import Landing from '@/pages/Landing'
import Login from '@/pages/Login'
import Register from '@/pages/Register'
import NotFound from '@/pages/NotFound'
import NotificationsPage from '@/pages/Notifications'

import CandidateDashboard from '@/pages/candidate/Dashboard'
import Resumes from '@/pages/candidate/Resumes'
import ResumeDetail from '@/pages/candidate/ResumeDetail'
import CandidateJobs from '@/pages/candidate/Jobs'
import CandidateJobDetail from '@/pages/candidate/JobDetail'
import CandidateApplications from '@/pages/candidate/Applications'
import CandidateApplicationDetail from '@/pages/candidate/ApplicationDetail'
import InterviewPrep from '@/pages/candidate/InterviewPrep'
import CandidateProfile from '@/pages/candidate/Profile'

import RecruiterDashboard from '@/pages/recruiter/Dashboard'
import RecruiterJobs from '@/pages/recruiter/Jobs'
import JobEditor from '@/pages/recruiter/JobEditor'
import JobApplicants from '@/pages/recruiter/JobApplicants'
import ApplicationReview from '@/pages/recruiter/ApplicationReview'
import RecruiterInterviews from '@/pages/recruiter/Interviews'
import RecruiterProfile from '@/pages/recruiter/Profile'

import AdminOverview from '@/pages/admin/Overview'
import AdminUsers from '@/pages/admin/Users'
import AdminReports from '@/pages/admin/Reports'
import AdminAuditLogs from '@/pages/admin/AuditLogs'

export default function App() {
  return (
    <>
      <ServerWakeBanner />
      <Routes>
      <Route path="/" element={<Landing />} />
      <Route path="/login" element={<Login />} />
      <Route path="/register" element={<Register />} />

      <Route element={<ProtectedRoute role="CANDIDATE" />}>
        <Route path="/candidate" element={<AppShell />}>
          <Route index element={<CandidateDashboard />} />
          <Route path="resumes" element={<Resumes />} />
          <Route path="resumes/:id" element={<ResumeDetail />} />
          <Route path="jobs" element={<CandidateJobs />} />
          <Route path="jobs/:id" element={<CandidateJobDetail />} />
          <Route path="applications" element={<CandidateApplications />} />
          <Route path="applications/:id" element={<CandidateApplicationDetail />} />
          <Route path="interview-prep" element={<InterviewPrep />} />
          <Route path="profile" element={<CandidateProfile />} />
          <Route path="notifications" element={<NotificationsPage />} />
        </Route>
      </Route>

      <Route element={<ProtectedRoute role="RECRUITER" />}>
        <Route path="/recruiter" element={<AppShell />}>
          <Route index element={<RecruiterDashboard />} />
          <Route path="jobs" element={<RecruiterJobs />} />
          <Route path="jobs/new" element={<JobEditor />} />
          <Route path="jobs/:id/edit" element={<JobEditor />} />
          <Route path="jobs/:id/applicants" element={<JobApplicants />} />
          <Route path="applications/:id" element={<ApplicationReview />} />
          <Route path="interviews" element={<RecruiterInterviews />} />
          <Route path="profile" element={<RecruiterProfile />} />
          <Route path="notifications" element={<NotificationsPage />} />
        </Route>
      </Route>

      <Route element={<ProtectedRoute role="ADMIN" />}>
        <Route path="/admin" element={<AppShell />}>
          <Route index element={<AdminOverview />} />
          <Route path="users" element={<AdminUsers />} />
          <Route path="reports" element={<AdminReports />} />
          <Route path="audit-logs" element={<AdminAuditLogs />} />
          <Route path="notifications" element={<NotificationsPage />} />
        </Route>
      </Route>

      <Route path="/candidate/*" element={<Navigate to="/candidate" replace />} />
      <Route path="/recruiter/*" element={<Navigate to="/recruiter" replace />} />
      <Route path="/admin/*" element={<Navigate to="/admin" replace />} />
      <Route path="*" element={<NotFound />} />
      </Routes>
    </>
  )
}
