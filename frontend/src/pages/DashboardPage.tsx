import React from 'react';
import { useRoles } from '../hooks/useRoles';
import { AdminDashboard } from '../components/AdminDashboard';
import { RecepcionistaDashboard } from '../components/RecepcionistaDashboard';
import { PacienteDashboard } from '../components/PacienteDashboard';
import { AuditorDashboard } from '../components/AuditorDashboard';
import { ShieldAlert } from 'lucide-react';

export const DashboardPage: React.FC = () => {
  const { roles } = useRoles();

  if (roles.includes('Admin')) {
    return <AdminDashboard />;
  }

  if (roles.includes('Recepcionista')) {
    return <RecepcionistaDashboard />;
  }

  if (roles.includes('Auditor')) {
    return <AuditorDashboard />;
  }

  if (roles.includes('Paciente')) {
    return <PacienteDashboard />;
  }

  return (
    <div className="bg-slate-900 border border-amber-500/40 rounded-xl p-8 text-center space-y-3 max-w-lg mx-auto mt-10">
      <ShieldAlert className="w-10 h-10 text-amber-400 mx-auto" />
      <h2 className="text-lg font-bold text-white">Sin rol asignado en Microsoft Entra ID</h2>
      <p className="text-sm text-slate-400">
        Tu cuenta autenticó correctamente, pero no posee App Roles asignados (`Admin`, `Recepcionista`, `Paciente` o `Auditor`). Solicita acceso al administrador del tenant.
      </p>
    </div>
  );
};
