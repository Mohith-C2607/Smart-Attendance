import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { api } from './api.js';
import { useAuth } from './auth.jsx';
import { useToast } from './ui.jsx';

/**
 * One click from a class to the scanning screen: reuse this user's open session from the last 12 hours,
 * otherwise start one now (lasting an hour).
 */
export function useTakeAttendance() {
  const nav = useNavigate();
  const toast = useToast();
  const { user } = useAuth();
  const [busyId, setBusyId] = useState(null);

  const take = async (cls) => {
    setBusyId(cls.id);
    try {
      const list = await api.get(`/sessions?classId=${cls.id}`);
      const cutoff = Date.now() - 12 * 3600 * 1000;
      const open = list.find((s) => s.status === 'OPEN' && s.teacherId === user.id && new Date(s.startsAt).getTime() > cutoff);
      if (open) { nav(`/sessions/${open.id}`); return; }
      const now = new Date();
      const s = await api.post('/sessions', {
        classId: cls.id, startsAt: now.toISOString(), endsAt: new Date(now.getTime() + 3600 * 1000).toISOString(),
      });
      nav(`/sessions/${s.id}`);
    } catch (x) { toast(x.message, 'bad'); setBusyId(null); }
  };
  return { take, busyId };
}
