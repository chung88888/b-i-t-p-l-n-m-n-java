import { lazy } from 'react'
import { Navigate, Route, Routes, useOutletContext } from 'react-router-dom'
import { useSession } from '../contexts/SessionContext'
import { AuthLayout } from '../layouts/AuthLayout'
import { WorkspaceLayout } from '../layouts/WorkspaceLayout'
import { ChangePasswordPage } from '../pages/auth/ChangePasswordPage'
import { LoginPage } from '../pages/auth/LoginPage'
import { RegisterPage } from '../pages/auth/RegisterPage'
import { RequestResetPage } from '../pages/auth/RequestResetPage'
import { ResetPasswordPage } from '../pages/auth/ResetPasswordPage'
import { ResetQueuePage } from '../pages/auth/ResetQueuePage'
import { MembersPage } from '../pages/members/MembersPage'
import { MemberDetailPage } from '../pages/members/MemberDetailPage'
import { PlansPage } from '../pages/membership/PlansPage'
import { CheckinPage, MemberCheckinPage } from '../pages/checkin/CheckinPage'
import { ClassesPage } from '../pages/booking/ClassesPage'
import { ClassDetailsPage } from '../pages/booking/ClassDetailsPage'
import { TrainingCatalogPage } from '../pages/booking/TrainingCatalogPage'
import { TrainerAssignmentsPage } from '../pages/booking/TrainerAssignmentsPage'
import { WorkSchedulesPage } from '../pages/booking/WorkSchedulesPage'
import { PtPage } from '../pages/booking/PtPage'
import { MyBookingsPage } from '../pages/booking/BookingHistory'
import { PosPage } from '../pages/commerce/PosPage'
import { OrderManagement } from '../pages/commerce/OrderManagement'
import { NotificationPage } from '../pages/notifications/NotificationPage'
import { EquipmentPage, EquipmentDetailPage } from '../pages/equipment/EquipmentPage'
import { RequireCoreAccess } from './CoreRoutes'
import { PortalPage } from '../pages/PortalPage'
import { RouteStatusPage } from '../pages/RouteStatusPage'
import { getPortalPath } from './access'
import type { UserSummary } from '../services/auth'

const EmployeesPage = lazy(() => import('../pages/administration/EmployeesPage').then((module) => ({ default: module.EmployeesPage })))
const ClubSettingsPage = lazy(() => import('../pages/administration/ClubSettingsPage').then((module) => ({ default: module.ClubSettingsPage })))
const InventoryPage = lazy(() => import('../pages/commerce/InventoryPage').then((module) => ({ default: module.InventoryPage })))
const FoodAdminPage = lazy(() => import('../pages/commerce/FoodAdminPage').then((module) => ({ default: module.FoodAdminPage })))
const FoodMenuPage = lazy(() => import('../pages/commerce/FoodMenuPage').then((module) => ({ default: module.FoodMenuPage })))
const MemberHomePage = lazy(() => import('../pages/member/MemberHomePage').then((module) => ({ default: module.MemberHomePage })))
const DashboardPage = lazy(() => import('../pages/reports/DashboardPage').then((module) => ({ default: module.DashboardPage })))
const ReportsPage = lazy(() => import('../pages/reports/ReportsPage').then((module) => ({ default: module.ReportsPage })))
const FinancePage = lazy(() => import('../pages/reports/FinancePage').then((module) => ({ default: module.FinancePage })))

export function AppRoutes() {
  const { session } = useSession()
  const home = session ? getPortalPath(session.user.roles) : '/dang-nhap'

  return (
    <Routes>
      <Route index element={<Navigate to={home} replace />} />
      <Route element={session ? <Navigate to={home} replace /> : <AuthLayout />}>
        <Route path="dang-nhap" element={<LoginPage />} />
        <Route path="dang-ky" element={<RegisterPage />} />
        <Route path="quen-mat-khau" element={<RequestResetPage />} />
        <Route path="dat-lai-mat-khau" element={<ResetPasswordPage />} />
      </Route>
      <Route element={<WorkspaceLayout />}>
        <Route path="quan-tri" element={<RequireCoreAccess access="operators"><DashboardPage /></RequireCoreAccess>} />
        <Route path="hoi-vien" element={<MemberLanding />} />
        <Route path="huan-luyen-vien" element={<PortalPage portal="/huan-luyen-vien" />} />
        <Route path="tai-khoan" element={<PortalPage />} />
        <Route path="quan-tri/nhan-vien" element={<RequireCoreAccess access="management"><EmployeesPage /></RequireCoreAccess>} />
        <Route path="quan-tri/cai-dat" element={<RequireCoreAccess access="admin"><ClubSettingsPage /></RequireCoreAccess>} />
        <Route path="quan-tri/hoi-vien" element={<RequireCoreAccess access="operators"><MembersPage /></RequireCoreAccess>} />
        <Route path="quan-tri/hoi-vien/:id" element={<RequireCoreAccess access="operators"><MemberDetailPage /></RequireCoreAccess>} />
        <Route path="quan-tri/huan-luyen-vien" element={<RequireCoreAccess access="management"><TrainingCatalogPage /></RequireCoreAccess>} />
        <Route path="quan-tri/huan-luyen-vien/:id/ca-lam" element={<RequireCoreAccess access="management"><WorkSchedulesPage /></RequireCoreAccess>} />
        <Route path="huan-luyen-vien/ca-lam" element={<RequireCoreAccess access="trainer"><WorkSchedulesPage own /></RequireCoreAccess>} />
        <Route path="huan-luyen-vien/hoi-vien" element={<RequireCoreAccess access="trainer"><TrainerAssignmentsPage own /></RequireCoreAccess>} />
        <Route path="quan-tri/huan-luyen-vien/:id/hoi-vien" element={<RequireCoreAccess access="management"><TrainerAssignmentsPage /></RequireCoreAccess>} />
        <Route path="quan-tri/check-in" element={<RequireCoreAccess access="checkin"><CheckinPage /></RequireCoreAccess>} />
        <Route path="hoi-vien/ho-so" element={<RequireCoreAccess access="member"><MemberDetailPage self /></RequireCoreAccess>} />
        <Route path="hoi-vien/check-in" element={<RequireCoreAccess access="member"><MemberCheckinPage /></RequireCoreAccess>} />
        <Route path="hoi-vien/lich-cua-toi" element={<RequireCoreAccess access="member"><MyBookingsPage /></RequireCoreAccess>} />
        <Route path="hoi-vien/thuc-don" element={<RequireCoreAccess access="member"><FoodMenuPage /></RequireCoreAccess>} />
        <Route path="hoi-vien/don-do-an" element={<RequireCoreAccess access="member"><OrderManagement kind="food" own /></RequireCoreAccess>} />
        <Route path="quan-tri/tong-quan" element={<RequireCoreAccess access="operators"><DashboardPage /></RequireCoreAccess>} />
        <Route path="quan-tri/bao-cao" element={<RequireCoreAccess access="management"><ReportsPage /></RequireCoreAccess>} />
        <Route path="quan-tri/tai-chinh" element={<RequireCoreAccess access="payments"><FinancePage /></RequireCoreAccess>} />
        <Route path="quan-tri/thiet-bi" element={<RequireCoreAccess access="operators"><EquipmentPage /></RequireCoreAccess>} />
        <Route path="quan-tri/thiet-bi/:id" element={<RequireCoreAccess access="operators"><EquipmentDetailPage /></RequireCoreAccess>} />
        <Route path="thong-bao" element={<NotificationPage />} />
        <Route path="quan-tri/kho" element={<RequireCoreAccess access="operators"><InventoryPage /></RequireCoreAccess>} />
        <Route path="quan-tri/ban-hang" element={<RequireCoreAccess access="pos"><PosPage /></RequireCoreAccess>} />
        <Route path="quan-tri/thuc-don" element={<RequireCoreAccess access="operators"><FoodAdminPage /></RequireCoreAccess>} />
        <Route path="quan-tri/don-do-an" element={<RequireCoreAccess access="food"><OrderManagement kind="food" /></RequireCoreAccess>} />
        <Route path="goi-tap" element={<PlansPage />} />
        <Route path="lich-lop" element={<ClassesPage />} />
        <Route path="lich-lop/:id" element={<ClassDetailsPage />} />
        <Route path="lich-pt" element={<PtPage />} />
        <Route path="doi-mat-khau" element={<ChangePasswordPage />} />
        <Route path="quan-tri/yeu-cau-mat-khau" element={<ResetQueuePage />} />
      </Route>
      <Route path="403" element={<RouteStatusPage forbidden />} />
      <Route path="*" element={<RouteStatusPage />} />
    </Routes>
  )
}

function MemberLanding() {
  const profile = useOutletContext<UserSummary>()
  if (!profile.roles.includes('MEMBER')) return <Navigate to="/403" replace />
  return profile.memberId ? <MemberHomePage /> : <PortalPage portal="/hoi-vien" />
}
