import { useEffect, useRef, useState } from 'react';
import { Activity, AlertTriangle, Boxes, ShoppingCart, TrendingUp, Radio } from 'lucide-react';
import { fetchAnaliticaAPI } from '../utils/api';
import { formatPrice } from '../utils/formatters';

// Indicadores calculados por el microservicio Analítica a partir de los tópicos Kafka
// nexus.ventas.eventos y nexus.inventario.eventos. Se actualizan cada 3 segundos.
const INTERVALO_MS = 3000;

const hora = (iso) =>
  new Date(iso).toLocaleTimeString('es-CL', { hour: '2-digit', minute: '2-digit', second: '2-digit' });

const Kpi = ({ icon: Icon, label, value, hint }) => (
  <div className="glass-card p-5">
    <div className="flex items-center gap-2 text-slate-400 text-xs uppercase tracking-wide">
      <Icon className="w-4 h-4 text-[#00f2fe]" /> {label}
    </div>
    <div className="text-2xl font-extrabold text-white mt-2">{value}</div>
    {hint && <div className="text-xs text-slate-500 mt-1">{hint}</div>}
  </div>
);

const Serie = ({ puntos }) => {
  const max = Math.max(1, ...puntos.map((p) => p.monto));
  return (
    <div className="flex items-end gap-2 h-36">
      {puntos.map((p) => (
        <div key={p.minuto} className="flex-1 flex flex-col items-center gap-1">
          <div
            className="w-full rounded-t-md bg-gradient-to-t from-[#7f00ff] to-[#00f2fe]"
            style={{ height: `${Math.max(2, (p.monto / max) * 120)}px` }}
            title={`${p.ordenes} órdenes · ${formatPrice(p.monto)}`}
          />
          <span className="text-[10px] text-slate-500">{hora(p.minuto).slice(0, 5)}</span>
        </div>
      ))}
    </div>
  );
};

const NIVEL = {
  QUIEBRE: 'bg-red-500/15 text-red-300 border-red-500/30',
  STOCK_BAJO: 'bg-amber-500/15 text-amber-300 border-amber-500/30',
};

export const Analitica = () => {
  const [datos, setDatos] = useState(null);
  const [error, setError] = useState('');
  const [actualizado, setActualizado] = useState(null);
  const timer = useRef(null);

  useEffect(() => {
    const cargar = async () => {
      try {
        setDatos(await fetchAnaliticaAPI());
        setActualizado(new Date());
        setError('');
      } catch (e) {
        setError(`${e.status ?? ''} ${e.message}`);
      }
    };
    cargar();
    timer.current = setInterval(cargar, INTERVALO_MS);
    return () => clearInterval(timer.current);
  }, []);

  const v = datos?.ventas;
  const inv = datos?.inventario;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-end justify-between gap-3">
        <h1 className="text-3xl font-extrabold text-white">
          Analítica <span className="text-[#00f2fe]">en vivo</span>
        </h1>
        <div className="flex items-center gap-2 text-xs text-slate-400">
          <Radio className="w-4 h-4 text-emerald-400 animate-pulse" />
          Stream Kafka · actualizado {actualizado ? actualizado.toLocaleTimeString('es-CL') : '—'}
        </div>
      </div>

      {error && (
        <div className="bg-red-500/10 border border-red-500/30 text-red-400 p-3 rounded-xl text-xs">{error}</div>
      )}

      {v && inv && (
        <>
          <div className="grid grid-cols-2 lg:grid-cols-5 gap-4">
            <Kpi icon={ShoppingCart} label="Órdenes" value={v.ordenes} hint={`${v.ordenesUltimoMinuto} en el último minuto`} />
            <Kpi icon={TrendingUp} label="Ventas" value={formatPrice(v.montoTotal)} />
            <Kpi icon={Activity} label="Ticket promedio" value={formatPrice(v.ticketPromedio)} />
            <Kpi icon={Boxes} label="Unidades vendidas" value={v.unidades} />
            <Kpi icon={AlertTriangle} label="Productos en alerta" value={inv.productosEnAlerta} hint={`${inv.quiebres} sin stock`} />
          </div>

          <div className="grid grid-cols-1 lg:grid-cols-3 gap-6">
            <div className="glass-card p-6 lg:col-span-2 space-y-4">
              <h2 className="font-bold text-white">Ventas por minuto (últimos 10)</h2>
              <Serie puntos={v.porMinuto} />
            </div>
            <div className="glass-card p-6 space-y-3">
              <h2 className="font-bold text-white">Eventos por partición</h2>
              {Object.entries(v.eventosPorParticion).map(([p, n]) => (
                <div key={p} className="flex justify-between text-sm text-slate-300 border-b border-white/5 pb-1">
                  <span>Partición {p}</span><span className="text-[#00f2fe] font-semibold">{n}</span>
                </div>
              ))}
              {Object.keys(v.eventosPorParticion).length === 0 && <p className="text-xs text-slate-500">Sin eventos aún</p>}
            </div>
          </div>

          <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
            <div className="glass-card p-6 space-y-3">
              <h2 className="font-bold text-white">Productos más vendidos</h2>
              <table className="w-full text-xs text-left text-slate-300">
                <thead className="text-slate-400"><tr><th className="py-2">Producto</th><th>Unidades</th><th className="text-right">Monto</th></tr></thead>
                <tbody>
                  {v.topProductos.map((p) => (
                    <tr key={p.productoId} className="border-t border-white/5">
                      <td className="py-2">{p.nombre}</td><td>{p.unidades}</td>
                      <td className="text-right text-[#00f2fe]">{formatPrice(p.monto)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <div className="glass-card p-6 space-y-3">
              <h2 className="font-bold text-white">Alertas de inventario</h2>
              {inv.enAlerta.length === 0 && <p className="text-xs text-slate-500">Sin productos bajo el mínimo</p>}
              {inv.enAlerta.map((p) => (
                <div key={p.productoId} className={`flex justify-between items-center text-xs border rounded-xl px-3 py-2 ${NIVEL[p.nivel]}`}>
                  <span>{p.nombre}</span>
                  <span>{p.nivel === 'QUIEBRE' ? 'Sin stock' : `${p.stock} / mín. ${p.minimo}`} · {p.origen}</span>
                </div>
              ))}
            </div>
          </div>

          <div className="glass-card p-6 space-y-3">
            <h2 className="font-bold text-white">Últimas ventas recibidas</h2>
            <table className="w-full text-xs text-left text-slate-300">
              <thead className="text-slate-400">
                <tr><th className="py-2">Orden</th><th>Unidades</th><th>Total</th><th>Partición</th><th>Offset</th><th>Hora</th></tr>
              </thead>
              <tbody>
                {v.ultimas.map((u) => (
                  <tr key={`${u.ordenId}-${u.offset}`} className="border-t border-white/5">
                    <td className="py-2">#{u.ordenId}</td><td>{u.unidades}</td><td>{formatPrice(u.total)}</td>
                    <td>{u.particion}</td><td>{u.offset}</td><td>{hora(u.fecha)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </>
      )}
    </div>
  );
};
