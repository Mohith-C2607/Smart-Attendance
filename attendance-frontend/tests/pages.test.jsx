import { cleanup, fireEvent, render, screen, waitFor, within } from '@testing-library/react';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';

vi.mock('@stomp/stompjs', () => ({ Client: class { activate() {} deactivate() {} subscribe() {} } }));

import { setToken } from '../src/api.js';
import { AuthProvider } from '../src/auth.jsx';
import { ToastProvider } from '../src/ui.jsx';
import AppRoutes from '../src/App.jsx';

const admin = { id: 1, name: 'Ada Admin', email: 'ada@x.com', role: 'ADMIN', status: 'ACTIVE' };
const cls = { id: 1, code: 'CS101', name: 'Intro to CS', section: 'A', term: '2026-1', archived: false, matchThreshold: null, studentCount: 2, teachers: [{ id: 2, name: 'Tina Teacher', email: 't@x.com', role: 'TEACHER', status: 'ACTIVE' }] };
const student = (id, roll, name, templateStatus) => ({ id, rollNo: roll, name, email: null, active: true, templateStatus, consentAt: null });
const sessionDto = { id: 5, classId: 1, classCode: 'CS101', className: 'Intro to CS', teacherId: 2, teacherName: 'Tina Teacher', startsAt: '2026-12-06T04:00:00Z', endsAt: '2026-12-06T05:00:00Z', status: 'OPEN', finalizedAt: null };

const routes = {
  'GET /auth/me': admin,
  'GET /reports/dashboard': { classes: 3, enrolledStudents: 42, sessionsToday: 2, averageAttendance30d: 88.5 },
  'GET /classes': [cls],
  'GET /classes/1': cls,
  'GET /classes/1/students': [student(1, 'R001', 'Ravi Kumar', 'CURRENT'), student(2, 'R002', 'Meena Iyer', 'NONE')],
  'GET /sessions': [sessionDto],
  'GET /sessions/5': {
    session: sessionDto, present: 1, enrolled: 2,
    attendance: [
      { id: 10, studentId: 1, rollNo: 'R001', name: 'Ravi Kumar', status: 'PRESENT', score: 0.71, source: 'AUTO', markedAt: '2026-12-06T04:05:00Z', hasTemplate: true },
      { id: 11, studentId: 2, rollNo: 'R002', name: 'Meena Iyer', status: 'ABSENT', score: null, source: 'AUTO', markedAt: null, hasTemplate: false },
    ],
    review: [
      { id: 1, box: { x: 10, y: 10, w: 50, h: 50 }, imageWidth: 640, imageHeight: 480, suggestedStudentId: null, suggestedName: null, score: 0.12, flagged: false, flagReason: null },
      { id: 2, box: { x: 90, y: 10, w: 50, h: 50 }, imageWidth: 640, imageHeight: 480, suggestedStudentId: 2, suggestedName: 'Meena Iyer', score: 0.33, flagged: true, flagReason: 'LOW_CONFIDENCE' },
    ],
  },
  'GET /sessions/5/audit': [],
  'GET /students': { content: [student(1, 'R001', 'Ravi Kumar', 'CURRENT'), student(2, 'R002', 'Meena Iyer', 'OUTDATED'), student(3, 'R003', 'Kiran Rao', 'NONE')], page: 0, size: 25, totalElements: 3, totalPages: 1 },
  'GET /users': [admin, { id: 2, name: 'Tina Teacher', email: 't@x.com', role: 'TEACHER', status: 'ACTIVE' }, { id: 3, name: 'Pending Pat', email: 'p@x.com', role: 'TEACHER', status: 'PENDING' }],
  'GET /students/1': { ...student(1, 'R001', 'Ravi Kumar', 'CURRENT'), classIds: [1] },
  'POST /classes/1/students': cls,
  'PUT /classes/1/teachers': cls,
  'PUT /students/1': student(1, 'R001', 'Ravi Kumar', 'CURRENT'),
  'PATCH /users/3/status': { id: 3, name: 'Pending Pat', email: 'p@x.com', role: 'TEACHER', status: 'ACTIVE' },
  'POST /sessions/5/scan': { imageWidth: 640, imageHeight: 480, present: 2, enrolled: 2, processingMs: 900, skippedOutdatedTemplates: 0, studentsWithoutTemplate: 0, faces: [
    { box: { x: 10, y: 10, w: 60, h: 60 }, studentId: 1, rollNo: 'R001', name: 'Ravi Kumar', score: 0.71, matched: true, flagged: false, flagReason: null },
    { box: { x: 100, y: 10, w: 60, h: 60 }, studentId: 2, rollNo: 'R002', name: 'Meena Iyer', score: 0.33, matched: false, flagged: true, flagReason: 'LOW_CONFIDENCE' },
    { box: { x: 200, y: 10, w: 60, h: 60 }, studentId: null, rollNo: null, name: null, score: 0.05, matched: false, flagged: false, flagReason: null }] },
  'PATCH /attendance/11': { id: 11, studentId: 2, rollNo: 'R002', name: 'Meena Iyer', status: 'PRESENT', score: null, source: 'MANUAL', markedAt: '2026-12-06T04:30:00Z', hasTemplate: true },
  'DELETE /sessions/5/review/1': null,
  'DELETE /sessions/5/review/2': null,
  'POST /sessions': sessionDto,
  'GET /sheets': [
    { sessionId: 5, classId: 1, classCode: 'CS101', className: 'Intro to CS', section: 'A', startsAt: '2026-12-06T04:00:00Z', endsAt: '2026-12-06T05:00:00Z', status: 'OPEN', present: 1, enrolled: 2, savedAt: null, fileName: null },
    { sessionId: 6, classId: 1, classCode: 'CS101', className: 'Intro to CS', section: 'A', startsAt: '2026-12-05T04:00:00Z', endsAt: '2026-12-05T05:00:00Z', status: 'FINALIZED', present: 2, enrolled: 2, savedAt: '2026-12-05T06:00:00Z', fileName: 'attendance-CS101-2026-12-05-0930.xlsx' },
  ],
  'POST /sheets/session/5': { sessionId: 5, classId: 1, classCode: 'CS101', className: 'Intro to CS', section: 'A', startsAt: '2026-12-06T04:00:00Z', endsAt: '2026-12-06T05:00:00Z', status: 'OPEN', present: 1, enrolled: 2, savedAt: '2026-12-06T05:30:00Z', fileName: 'attendance-CS101-2026-12-06-0930.xlsx' },
  'GET /sheets/session/5/file': 'xlsx',
  'GET /sheets/session/6/file': 'xlsx',
  'POST /students': student(9, 'R009', 'New Kid', 'NONE'),
  'POST /students/9/enroll': { student: student(9, 'R009', 'New Kid', 'CURRENT'), quality: [] },
  'GET /reports/classes/1': { classId: 1, classCode: 'CS101', className: 'Intro to CS', from: '2026-11-06', to: '2026-12-06', sessions: 4, minPercentage: 75,
    rows: [{ studentId: 1, rollNo: 'R001', name: 'Ravi Kumar', present: 4, late: 0, excused: 0, absent: 0, counted: 4, percentage: 100, belowMinimum: false },
           { studentId: 2, rollNo: 'R002', name: 'Meena Iyer', present: 1, late: 0, excused: 0, absent: 3, counted: 4, percentage: 25, belowMinimum: true }] },
  'POST /auth/login': { token: 't', userId: 1, name: 'Ada Admin', email: 'ada@x.com', role: 'ADMIN' },
};

const calls = [];
beforeEach(() => {
  calls.length = 0;
  globalThis.fetch = vi.fn(async (url, opts = {}) => {
    const path = new URL(url).pathname.replace(/^\/api/, '');
    const key = `${opts.method || 'GET'} ${path}`;
    calls.push(key);
    const body = routes[key];
    if (body === undefined) return { ok: false, status: 404, json: async () => ({ message: `no mock for ${key}` }), text: async () => '' };
    return { ok: true, status: 200, json: async () => body, text: async () => JSON.stringify(body), blob: async () => new Blob(['xlsx']) };
  });
});
afterEach(() => { cleanup(); setToken(null); });

const renderAt = (path) => render(
  <MemoryRouter initialEntries={[path]}><ToastProvider><AuthProvider><AppRoutes /></AuthProvider></ToastProvider></MemoryRouter>);

describe('auth', () => {
  it('redirects to login without a token and logs in', async () => {
    renderAt('/classes');
    expect(await screen.findByText('Welcome back')).toBeTruthy();
    fireEvent.change(screen.getByLabelText('Email'), { target: { value: 'ada@x.com' } });
    fireEvent.change(screen.getByLabelText('Password'), { target: { value: 'secret-pass-1' } });
    fireEvent.click(screen.getByText('Log in', { selector: 'button' }));
    expect(await screen.findByText('Intro to CS')).toBeTruthy();   // returned to the page that was requested
    expect(calls).toContain('POST /auth/login');
  });

  it('shows the registration form', async () => {
    renderAt('/register');
    expect(await screen.findByText('Teacher registration')).toBeTruthy();
  });
});

describe('pages (admin)', () => {
  beforeEach(() => setToken('t'));
  const cases = [
    ['/', 'Hello, Ada'],
    ['/', '88.5%'],
    ['/classes', 'Intro to CS'],
    ['/classes/1', 'Take attendance'],
    ['/students', 'Meena Iyer'],
    ['/users', 'Waiting for approval (1)'],
    ['/account', 'Change password'],
    ['/classes/1/report', 'Attendance report'],
    ['/classes/1/report', 'Below'],
    ['/sessions/5', 'Needs your review (2)'],
  ];
  it.each(cases)('%s shows "%s"', async (path, text) => {
    renderAt(path);
    expect(await screen.findAllByText(text, { exact: false })).not.toHaveLength(0);
  });

  it('session page counts present students and lists the roster', async () => {
    renderAt('/sessions/5');
    expect(await screen.findByText('1 / 2')).toBeTruthy();
    expect(screen.getAllByText('Ravi Kumar').length).toBeGreaterThan(0);
    expect(screen.getByText('No face enrolled')).toBeTruthy();
  });

  it('student list marks outdated templates and opens the enroll dialog', async () => {
    renderAt('/students');
    expect(await screen.findByText('Re-enroll needed')).toBeTruthy();
    fireEvent.click(screen.getAllByText('Re-enroll')[0]);
    expect(await screen.findByText(/Enroll face: /)).toBeTruthy();
    const enroll = within(screen.getByRole('dialog')).getByText('Enroll', { selector: 'button.primary' });
    expect(enroll.disabled).toBe(true);   // needs 3 photos and consent
  });

  it('non-admins cannot open the users page', async () => {
    routes['GET /auth/me'] = { ...admin, role: 'TEACHER' };
    renderAt('/users');
    await waitFor(() => expect(screen.queryByText('Waiting for approval (1)')).toBeNull());
    expect(await screen.findByText(/Hello, Ada/)).toBeTruthy();   // redirected to the dashboard
    routes['GET /auth/me'] = admin;
  });

  it('admin assigns teachers to a class (only active teachers are offered)', async () => {
    renderAt('/classes/1');
    fireEvent.click(await screen.findByText('Assign teachers'));
    expect(await screen.findByText(/Assign teachers: CS101/)).toBeTruthy();
    expect(await screen.findByLabelText(/Tina Teacher/)).toBeTruthy();
    expect(screen.queryByText(/Pending Pat/)).toBeNull();
    fireEvent.click(screen.getByText('Save teachers'));
    await waitFor(() => expect(calls).toContain('PUT /classes/1/teachers'));
  });

  it('admin adds a student to a class from the class page', async () => {
    renderAt('/classes/1');
    fireEvent.click(await screen.findByText('Add students'));
    expect(await screen.findAllByText('In class')).toHaveLength(2);   // Ravi and Meena are already in
    fireEvent.click(await screen.findByText('Add', { selector: 'button' }));   // only Kiran can be added
    await waitFor(() => expect(calls).toContain('POST /classes/1/students'));
  });

  it('student form lets the admin pick classes and keeps current memberships', async () => {
    renderAt('/students');
    fireEvent.click((await screen.findAllByText('Edit', { selector: 'button' }))[0]);
    const box = await screen.findByLabelText(/CS101/);
    await waitFor(() => expect(box.checked).toBe(true));   // loaded from the student's current classes
    fireEvent.click(screen.getByText('Save', { selector: 'button.primary' }));
    await waitFor(() => expect(calls).toContain('PUT /students/1'));
  });

  describe('admin dashboard and enrollment (reference doc flow)', () => {
    it('shows a Teachers block with each teacher\'s classes and lets the admin assign classes', async () => {
      renderAt('/');
      expect(await screen.findByText('Teachers (2)')).toBeTruthy();
      expect(screen.getAllByText('Tina Teacher').length).toBeGreaterThan(0);
      fireEvent.click(await screen.findByText('Assign classes'));
      const box = await screen.findByLabelText(/CS101/);
      expect(box.checked).toBe(true);                 // Tina already teaches CS101
      fireEvent.click(box);                           // untick it
      fireEvent.click(screen.getByText('Save classes'));
      await waitFor(() => expect(calls).toContain('PUT /classes/1/teachers'));
    });

    it('lets the admin approve a pending teacher straight from the dashboard', async () => {
      renderAt('/');
      fireEvent.click(await screen.findByText('Approve'));
      await waitFor(() => expect(calls).toContain('PATCH /users/3/status'));
    });

    it('offers assign-teacher and add-students on every class row', async () => {
      renderAt('/');
      expect(await screen.findByText('Classes (1)')).toBeTruthy();
      fireEvent.click(screen.getAllByText('Assign teacher', { selector: 'button' })[0]);
      expect(await screen.findByText(/Assign teachers: CS101/)).toBeTruthy();
    });

    it('enrolls a student with class and photos in one form', async () => {
      URL.createObjectURL = () => 'blob:test'; URL.revokeObjectURL = () => {};
      const { container } = renderAt('/students/enroll');
      expect(await screen.findByText('1. Student and class')).toBeTruthy();
      const submit = screen.getByText('Enroll student', { selector: 'button.primary' });
      expect(submit.disabled).toBe(true);
      fireEvent.change(screen.getByLabelText('Roll number'), { target: { value: 'R009' } });
      fireEvent.change(screen.getByLabelText('Name'), { target: { value: 'New Kid' } });
      fireEvent.click(await screen.findByLabelText(/CS101/));
      const pics = [1, 2, 3].map((i) => new File(['x'], `p${i}.jpg`, { type: 'image/jpeg' }));
      fireEvent.change(container.querySelector('input[type=file]'), { target: { files: pics } });
      fireEvent.click(screen.getByLabelText(/has consented/));
      await waitFor(() => expect(submit.disabled).toBe(false));
      fireEvent.click(submit);
      expect(await screen.findByText('Student enrolled')).toBeTruthy();
      expect(calls.indexOf('POST /students')).toBeLessThan(calls.indexOf('POST /students/9/enroll'));
    });

    it('students list has a Classes action that saves the assignment', async () => {
      renderAt('/students');
      fireEvent.click((await screen.findAllByText('Classes', { selector: 'button' }))[0]);
      expect(await screen.findByText('Classes for Ravi Kumar')).toBeTruthy();
      const box = await screen.findByLabelText(/CS101/);
      await waitFor(() => expect(box.checked).toBe(true));
      fireEvent.click(screen.getByText('Save classes'));
      await waitFor(() => expect(calls).toContain('PUT /students/1'));
    });
  });

  describe('teacher takes attendance', () => {
    const teacher = { ...admin, id: 2, name: 'Tina Teacher', role: 'TEACHER' };
    beforeEach(() => { routes['GET /auth/me'] = teacher; });
    afterEach(() => { routes['GET /auth/me'] = admin; routes['GET /sessions'] = [sessionDto]; });

    it('has a one-click Take attendance that reuses the open session of the last hours', async () => {
      routes['GET /sessions'] = [{ ...sessionDto, teacherId: 2, startsAt: new Date().toISOString() }];
      renderAt('/');
      fireEvent.click((await screen.findAllByText('Take attendance', { selector: 'button' }))[0]);
      expect(await screen.findByText(/Needs your review/)).toBeTruthy();       // landed on the scan page
      expect(calls).not.toContain('POST /sessions');
    });

    it('starts a new session when none is open', async () => {
      routes['GET /sessions'] = [];
      renderAt('/');
      fireEvent.click((await screen.findAllByText('Take attendance', { selector: 'button' }))[0]);
      await waitFor(() => expect(calls).toContain('POST /sessions'));
      expect(await screen.findByText(/Needs your review/)).toBeTruthy();
    });
  });

  describe('scan page', () => {
    it('uploading a photo scans it and shows green, gold and red results', async () => {
      URL.createObjectURL = () => 'blob:test'; URL.revokeObjectURL = () => {};
      const { container } = renderAt('/sessions/5');
      fireEvent.click(await screen.findByText('Upload photo', { selector: 'button' }));
      const file = new File(['x'], 'class.jpg', { type: 'image/jpeg' });
      fireEvent.change(container.querySelector('input[type=file]'), { target: { files: [file] } });
      expect(await screen.findByText('3 faces found')).toBeTruthy();
      expect(screen.getByText('1 recognised')).toBeTruthy();
      expect(screen.getByText('1 to review')).toBeTruthy();
      expect(screen.getByText('1 not recognised')).toBeTruthy();
      expect(screen.getByText('Ravi Kumar 71%')).toBeTruthy();                 // green box label
      expect(screen.getByText(/Review: Meena Iyer\? 33%/)).toBeTruthy();       // gold box label
      expect(container.querySelectorAll('.box.bad').length).toBe(1);            // red box
      expect(calls).toContain('POST /sessions/5/scan');
    });

    it('marks a student with a pending suggestion as Review in the table', async () => {
      renderAt('/sessions/5');
      expect(await screen.findByText('Review', { selector: '.badge' })).toBeTruthy();
    });

    it('confirms a suggested match: marks present and clears the review item', async () => {
      renderAt('/sessions/5');
      fireEvent.click(await screen.findByText('Confirm present'));
      await waitFor(() => expect(calls).toContain('DELETE /sessions/5/review/2'));
      expect(calls).toContain('PATCH /attendance/11');
    });

    it('lets the teacher say who an unrecognised face is', async () => {
      renderAt('/sessions/5');
      const select = await screen.findByLabelText('Who is this?');
      fireEvent.change(select, { target: { value: '2' } });
      fireEvent.click(screen.getByText('Mark present', { selector: 'button' }));
      await waitFor(() => expect(calls).toContain('DELETE /sessions/5/review/1'));
      expect(calls).toContain('PATCH /attendance/11');
    });
  });

  describe('excel sheets', () => {
    const teacher = { ...admin, id: 2, name: 'Tina Teacher', role: 'TEACHER' };
    beforeEach(() => {
      URL.createObjectURL = () => 'blob:x'; URL.revokeObjectURL = () => {};
      vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});
    });
    afterEach(() => { routes['GET /auth/me'] = admin; vi.restoreAllMocks(); });

    it('the teacher dashboard lists sheets: exported ones can be downloaded again, others exported', async () => {
      routes['GET /auth/me'] = teacher;
      renderAt('/');
      expect(await screen.findByText('Attendance sheets (Excel)')).toBeTruthy();
      expect(screen.getByText('Not exported yet')).toBeTruthy();
      expect(screen.getByText('Export Excel', { selector: 'button' })).toBeTruthy();
      expect(screen.getByText('Download', { selector: 'button' })).toBeTruthy();
      expect(screen.getByText('Update', { selector: 'button' })).toBeTruthy();
    });

    it('Export Excel on the dashboard saves the sheet and downloads it', async () => {
      routes['GET /auth/me'] = teacher;
      renderAt('/');
      fireEvent.click(await screen.findByText('Export Excel', { selector: 'button' }));
      await waitFor(() => expect(calls).toContain('GET /sheets/session/5/file'));
      expect(calls.indexOf('POST /sheets/session/5')).toBeLessThan(calls.indexOf('GET /sheets/session/5/file'));
    });

    it('Download re-downloads the saved sheet without rebuilding it', async () => {
      routes['GET /auth/me'] = teacher;
      renderAt('/');
      fireEvent.click(await screen.findByText('Download', { selector: 'button' }));
      await waitFor(() => expect(calls).toContain('GET /sheets/session/6/file'));
      expect(calls).not.toContain('POST /sheets/session/6');
    });

    it('the scan page has an Export Excel button', async () => {
      renderAt('/sessions/5');
      fireEvent.click(await screen.findByText('Export Excel', { selector: 'button' }));
      await waitFor(() => expect(calls).toContain('GET /sheets/session/5/file'));
      expect(calls).toContain('POST /sheets/session/5');
    });

    it('the admin dashboard is unchanged (no sheets card)', async () => {
      renderAt('/');
      expect(await screen.findByText('Teachers (2)')).toBeTruthy();
      expect(screen.queryByText('Attendance sheets (Excel)')).toBeNull();
    });
  });
});
