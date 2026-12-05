import React, { useEffect, useState } from 'react';
import { reportService } from '../services/report.service';
import { auditService } from '../services/audit.service';
import type { DashboardKPIs, SpecialtyReport } from '../types/report.types';
import type { AuditLogEntry } from '../types/audit.types';
import { BarChart3, Users, CheckCircle2, Clock, DollarSign, ShieldAlert } from 'lucide-react';

export const AdminDashboard: React.FC = () => {
  const [kpis, setKpis] = useState<DashboardKPIs | null>(null);
  const [specialties, setSpecialties] = useState<SpecialtyReport[]>([]);
  const [recentLogs, setRecentLogs] = useState<AuditLogEntry[]>([]);
  const [loading, setLoading] = useState<boolean>(true);
  const [errorStatus, setErrorStatus] = useState<number | null>(null);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    Promise.all([
      reportService.getKPIs(),
      reportService.getSpecialtyReport().catch(() => []),
      auditService.getAuditLogs().catch(() => []),
    ])
      .then(([kpiData, specData, auditData]) => {
        if (!active) return;
        setKpis(kpiData);
        setSpecialties(specData.slice(0, 5));
        setRecentLogs(auditData.slice(0, 4));
        setErrorStatus(null);
      })
      .catch((err) => {
        if (!active) return;
        const status = err.response?.status || 500;
        const msg = err.response?.data?.message || err.message || 'Error al obtener KPIs de administración desde BFF.';
        setErrorStatus(status);
        setErrorMessage(msg);
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, []);

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <h2 className="text-2xl font-bold text-white flex items-center gap-2">
            <BarChart3 className="w-6 h-6 text-purple-400" /> Panel de Administración Global
          </h2>
          <p className="text-slate-400 text-sm">Vista consolidada de KPIs, métricas de atención y nivel de servicio en tiempo real desde RDS.</p>
        </div>
        <span className="px-3 py-1 bg-purple-500/10 text-purple-400 border border-purple-500/20 text-xs font-semibold rounded-full">
          Rol: Admin
        </span>
      </div>

      {errorStatus === 401 && (
        <div className="bg-slate-900 border border-rose-500/40 rounded-xl p-6 text-center space-y-3 shadow-xl">
          <div className="w-10 h-10 bg-rose-500/10 text-rose-400 rounded-full flex items-center justify-center mx-auto border border-rose-500/20">
            <ShieldAlert className="w-5 h-5" />
          </div>
          <h3 className="text-base font-bold text-white">401 — Error de Autenticación</h3>
          <p className="text-xs text-slate-300 max-w-md mx-auto">{errorMessage}</p>
        </div>
      )}

      {errorStatus === 403 && (
        <div className="bg-slate-900 border border-amber-500/40 rounded-xl p-6 text-center space-y-3 shadow-xl">
          <div className="w-10 h-10 bg-amber-500/10 text-amber-400 rounded-full flex items-center justify-center mx-auto border border-amber-500/20">
            <ShieldAlert className="w-5 h-5" />
          </div>
          <h3 className="text-base font-bold text-white">403 — Acceso Denegado</h3>
          <p className="text-xs text-slate-300 max-w-md mx-auto">{errorMessage}</p>
        </div>
      )}

      {errorStatus !== null && errorStatus !== 401 && errorStatus !== 403 && (
        <div className="bg-slate-900 border border-slate-700 rounded-xl p-6 text-center space-y-3 shadow-xl">
          <h3 className="text-base font-bold text-white">Error de Conexión BFF</h3>
          <p className="text-xs text-slate-300 max-w-md mx-auto">{errorMessage}</p>
        </div>
      )}

      {loading ? (
        <div className="p-8 text-center text-slate-400 animate-pulse">Cargando métricas de administración...</div>
      ) : !errorStatus && (
        <div className="grid grid-cols-1 md:grid-cols-2 lg:grid-cols-4 gap-4">
          <div className="bg-slate-800/60 border border-slate-700/60 rounded-xl p-5">
            <div className="flex items-center justify-between text-slate-400 mb-2">
              <span className="text-xs font-medium uppercase tracking-wider">Total Atenciones</span>
              <Users className="w-4 h-4 text-emerald-400" />
            </div>
            <p className="text-3xl font-extrabold text-white">{kpis?.totalAppointments ?? 0}</p>
            <span className="text-xs text-emerald-400 font-medium">Registros totales en RDS</span>
          </div>

          <div className="bg-slate-800/60 border border-slate-700/60 rounded-xl p-5">
            <div className="flex items-center justify-between text-slate-400 mb-2">
              <span className="text-xs font-medium uppercase tracking-wider">Confirmadas / Completadas</span>
              <CheckCircle2 className="w-4 h-4 text-blue-400" />
            </div>
            <p className="text-3xl font-extrabold text-white">{kpis?.completedAppointments ?? 0}</p>
            <span className="text-xs text-blue-400 font-medium">{kpis?.patientSatisfactionRate ?? 0}% de resolución</span>
          </div>

          <div className="bg-slate-800/60 border border-slate-700/60 rounded-xl p-5">
            <div className="flex items-center justify-between text-slate-400 mb-2">
              <span className="text-xs font-medium uppercase tracking-wider">Pendientes</span>
              <Clock className="w-4 h-4 text-amber-400" />
            </div>
            <p className="text-3xl font-extrabold text-white">{kpis?.pendingAppointments ?? 0}</p>
            <span className="text-xs text-amber-400 font-medium">En cola de atención</span>
          </div>

          <div className="bg-slate-800/60 border border-slate-700/60 rounded-xl p-5">
            <div className="flex items-center justify-between text-slate-400 mb-2">
              <span className="text-xs font-medium uppercase tracking-wider">Ingresos Estimados</span>
              <DollarSign className="w-4 h-4 text-purple-400" />
            </div>
            <p className="text-2xl font-extrabold text-white">${(kpis?.monthlyRevenue ?? 0).toLocaleString('es-CL')}</p>
            <span className="text-xs text-purple-400 font-medium">Valorización real de atenciones</span>
          </div>
        </div>
      )}

      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        <div className="bg-slate-800/40 border border-slate-700/50 rounded-xl p-5">
          <h3 className="text-lg font-bold text-white mb-3 flex items-center gap-2">
            <BarChart3 className="w-5 h-5 text-emerald-400" /> Resumen por Especialidad (RDS)
          </h3>
          {specialties.length === 0 ? (
            <p className="text-xs text-slate-500 py-4">Sin atenciones agrupadas aún.</p>
          ) : (
            <ul className="space-y-3 text-sm">
              {specialties.map((spec) => (
                <li key={spec.specialtyName} className="flex justify-between items-center bg-slate-900/50 p-3 rounded-lg border border-slate-800">
                  <span className="text-slate-300">{spec.specialtyName}</span>
                  <span className="font-bold text-emerald-400">
                    {spec.count} atenciones ({spec.percentage}%)
                  </span>
                </li>
              ))}
            </ul>
          )}
        </div>

        <div className="bg-slate-800/40 border border-slate-700/50 rounded-xl p-5">
          <h3 className="text-lg font-bold text-white mb-3 flex items-center gap-2">
            <ShieldAlert className="w-5 h-5 text-amber-400" /> Eventos Recientes de Auditoría
          </h3>
          {recentLogs.length === 0 ? (
            <p className="text-xs text-slate-500 py-4">Sin eventos registrados recientemente.</p>
          ) : (
            <div className="space-y-3 text-xs">
              {recentLogs.map((logItem) => (
                <div key={logItem.id} className="bg-slate-900/50 p-3 rounded-lg border border-slate-800 flex items-start gap-3">
                  <span className={`px-2 py-0.5 rounded font-mono shrink-0 ${
                    logItem.status === 'SUCCESS'
                      ? 'bg-emerald-500/20 text-emerald-400'
                      : 'bg-amber-500/20 text-amber-400'
                  }`}>
                    {logItem.status}
                  </span>
                  <div className="min-w-0">
                    <p className="text-slate-200 font-semibold truncate">{logItem.action}</p>
                    <p className="text-slate-400 truncate">{logItem.user} — {logItem.details}</p>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
};
