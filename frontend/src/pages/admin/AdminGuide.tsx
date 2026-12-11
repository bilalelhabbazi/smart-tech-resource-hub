import GuideView from '../../components/GuideView'

/** Guide de l'administrateur (rôle ADMIN, servi par /api/admin/guide). */
export default function AdminGuide() {
  return <GuideView endpoint="/admin/guide" banner={false} crumbs={[]} />
}
