import {
  BadgeCheck, BarChart3, Bell, Box, CalendarCheck, CalendarClock, CalendarDays, CookingPot, CreditCard,
  Dumbbell, IdCard, KeyRound, LayoutGrid, ReceiptText, ScanLine, Settings, ShoppingBag, ContactRound, UserRoundCog, UsersRound,
  Utensils, Wrench, type LucideIcon,
} from 'lucide-react'
import { canManagePasswordResets } from '../routes/access'
import { canManage, canOperate } from '../routes/coreAccess'
import type { UserSummary } from '../services/auth'

export type WorkspaceEntry = { to: string; label: string; icon: LucideIcon; exact?: boolean; alias?: string }
export type WorkspaceSection = { label: string; items: WorkspaceEntry[] }

export function workspaceSections(profile: UserSummary): WorkspaceSection[] {
  const sections: WorkspaceSection[] = []
  const management = canManage(profile)
  const operations = management || profile.roles.includes('STAFF')

  if (operations) {
    sections.push({
      label: 'Vận hành',
      items: [
        { to: '/quan-tri', alias: '/quan-tri/tong-quan', exact: true, label: 'Tổng quan', icon: LayoutGrid },
        { to: '/quan-tri/hoi-vien', label: 'Hội viên', icon: UsersRound },
        ...(canOperate(profile, 'CHECKIN_WRITE') ? [{ to: '/quan-tri/check-in', label: 'Check-in tại quầy', icon: ScanLine }] : []),
        ...(management ? [{ to: '/quan-tri/huan-luyen-vien', label: 'Huấn luyện & phòng tập', icon: UserRoundCog }] : []),
        { to: '/quan-tri/thiet-bi', label: 'Thiết bị', icon: Wrench },
        ...(management ? [{ to: '/quan-tri/nhan-vien', label: 'Nhân viên', icon: ContactRound }] : []),
        ...(profile.roles.includes('ADMIN') ? [{ to: '/quan-tri/cai-dat', label: 'Cài đặt', icon: Settings }] : []),
      ],
    }, {
      label: 'Kinh doanh',
      items: [
        { to: '/quan-tri/kho', label: 'Kho hàng', icon: Box },
        ...(canOperate(profile, 'POS_WRITE') ? [{ to: '/quan-tri/ban-hang', label: 'Bán hàng', icon: ShoppingBag }] : []),
        { to: '/quan-tri/thuc-don', label: 'Quản lý thực đơn', icon: CookingPot },
        ...(canOperate(profile, 'FOOD_ORDERS_MANAGE') ? [{ to: '/quan-tri/don-do-an', label: 'Đơn tại quầy', icon: ReceiptText }] : []),
        ...(canOperate(profile, 'PAYMENTS_CONFIRM') ? [{ to: '/quan-tri/tai-chinh', label: 'Tài chính', icon: CreditCard }] : []),
        ...(management ? [{ to: '/quan-tri/bao-cao', label: 'Báo cáo', icon: BarChart3 }] : []),
      ],
    })
  }

  if (profile.roles.includes('MEMBER') && profile.memberId) {
    sections.push({
      label: 'Hội viên',
      items: [
        { to: '/hoi-vien', exact: true, label: 'Tổng quan hội viên', icon: LayoutGrid },
        { to: '/hoi-vien/ho-so', label: 'Hồ sơ của tôi', icon: IdCard },
        { to: '/hoi-vien/check-in', label: 'Check-in của tôi', icon: ScanLine },
        { to: '/hoi-vien/lich-cua-toi', label: 'Lịch của tôi', icon: CalendarCheck },
        { to: '/hoi-vien/thuc-don', label: 'Thực đơn', icon: Utensils },
        { to: '/hoi-vien/don-do-an', label: 'Đơn đồ ăn', icon: ReceiptText },
      ],
    })
  }

  sections.push({
    label: 'Tập luyện',
    items: [
      { to: '/goi-tap', label: 'Gói tập', icon: CreditCard },
      { to: '/lich-lop', label: 'Lớp tập', icon: CalendarDays },
      { to: '/lich-pt', label: 'Lịch PT', icon: Dumbbell },
      ...(profile.roles.includes('TRAINER') && profile.trainerId
        ? [{ to: '/huan-luyen-vien/ca-lam', label: 'Ca làm của tôi', icon: CalendarClock },
          { to: '/huan-luyen-vien/hoi-vien', label: 'Hội viên phụ trách', icon: UsersRound }] : []),
    ],
  }, {
    label: 'Cá nhân',
    items: [
      { to: '/thong-bao', label: 'Thông báo', icon: Bell },
      { to: '/tai-khoan', alias: '/huan-luyen-vien', exact: true, label: 'Tài khoản', icon: IdCard },
      { to: '/doi-mat-khau', label: 'Đổi mật khẩu', icon: KeyRound },
      ...(canManagePasswordResets(profile.roles)
        ? [{ to: '/quan-tri/yeu-cau-mat-khau', label: 'Yêu cầu mật khẩu', icon: BadgeCheck }] : []),
    ],
  })
  return sections
}

export function activeWorkspaceEntry(sections: WorkspaceSection[], pathname: string) {
  return sections.flatMap((section) => section.items).find((entry) =>
    pathname === entry.to || pathname === entry.alias || (!entry.exact && pathname.startsWith(`${entry.to}/`)),
  )
}
