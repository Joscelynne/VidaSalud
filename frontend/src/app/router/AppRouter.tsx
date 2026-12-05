import React, { Suspense, lazy } from 'react';
import { Routes, Route, Navigate } from 'react-router-dom';
import { MainLayout } from '../../layouts/MainLayout';
import { ProtectedRoute } from '../../guards/ProtectedRoute';
import { RoleGuard } from '../../guards/RoleGuard';

import { LoginPage } from '../../pages/LoginPage';
import { DashboardPage } from '../../pages/DashboardPage';
import { UnauthorizedPage } from '../../pages/UnauthorizedPage';

const AppointmentsPage = lazy(() =>
  import('../../pages/AppointmentsPage').then((m) => ({ default: m.AppointmentsPage }))
);
const CatalogPage = lazy(() =>
  import('../../pages/CatalogPage').then((m) => ({ default: m.CatalogPage }))
);
const ReportsPage = lazy(() =>
  import('../../pages/ReportsPage').then((m) => ({ default: m.ReportsPage }))
);
const AuditPage = lazy(() =>
  import('../../pages/AuditPage').then((m) => ({ default: m.AuditPage }))
);
const RabbitMQAdminPage = lazy(() =>
  import('../../pages/RabbitMQAdminPage').then((m) => ({ default: m.RabbitMQAdminPage }))
);
const KafkaAdminPage = lazy(() =>
  import('../../pages/KafkaAdminPage').then((m) => ({ default: m.KafkaAdminPage }))
);

const PageLoader: React.FC = () => (
  <div className="p-8 text-center text-slate-400 animate-pulse text-sm">Cargando módulo...</div>
);

export const AppRouter: React.FC = () => {
  return (
    <Suspense fallback={<PageLoader />}>
      <Routes>
      {/* Ruta pública de Autenticación con MSAL */}
      <Route path="/login" element={<LoginPage />} />

      {/* Rutas Protegidas en MainLayout */}
      <Route
        element={
          <ProtectedRoute>
            <MainLayout />
          </ProtectedRoute>
        }
      >
        <Route path="/dashboard" element={<DashboardPage />} />

        {/* Atenciones Médicas: Admin, Recepcionista, Paciente */}
        <Route
          path="/appointments"
          element={
            <RoleGuard allowedRoles={['Admin', 'Recepcionista', 'Paciente']}>
              <AppointmentsPage />
            </RoleGuard>
          }
        />

        {/* Catálogo de Especialidades: Admin, Recepcionista */}
        <Route
          path="/catalog"
          element={
            <RoleGuard allowedRoles={['Admin', 'Recepcionista']}>
              <CatalogPage />
            </RoleGuard>
          }
        />

        {/* Reportería Gerencial: Admin */}
        <Route
          path="/reports"
          element={
            <RoleGuard allowedRoles={['Admin']}>
              <ReportsPage />
            </RoleGuard>
          }
        />

        {/* Auditoría: Admin, Auditor */}
        <Route
          path="/audit"
          element={
            <RoleGuard allowedRoles={['Admin', 'Auditor']}>
              <AuditPage />
            </RoleGuard>
          }
        />

        {/* Administración RabbitMQ: Admin */}
        <Route
          path="/admin/rabbitmq"
          element={
            <RoleGuard allowedRoles={['Admin']}>
              <RabbitMQAdminPage />
            </RoleGuard>
          }
        />

        {/* Streaming & Administración Kafka (EP5 / EP6): Admin */}
        <Route
          path="/admin/kafka"
          element={
            <RoleGuard allowedRoles={['Admin']}>
              <KafkaAdminPage />
            </RoleGuard>
          }
        />

        {/* Página de Sin Autorización (403) */}
        <Route path="/unauthorized" element={<UnauthorizedPage />} />
      </Route>

      {/* Redirección por defecto */}
      <Route path="*" element={<Navigate to="/dashboard" replace />} />
      </Routes>
    </Suspense>
  );
};
