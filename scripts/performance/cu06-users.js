// k6 run -e BASE_URL=https://staging.example/api/v1 -e ADMIN_TOKEN=... scripts/performance/cu06-users.js
// Ejecutar solo en un entorno de prueba equivalente a producción; no imprime el token.
import http from 'k6/http';
import { check, sleep } from 'k6';

export const options = {
  vus: 20,
  duration: '30s',
  thresholds: {
    http_req_duration: ['p(95)<=3000'],
    http_req_failed: ['rate==0'],
    checks: ['rate==1'],
  },
};

export function setup() {
  if (!__ENV.BASE_URL || !__ENV.ADMIN_TOKEN) {
    throw new Error('Se requieren BASE_URL y ADMIN_TOKEN de una cuenta administradora de prueba');
  }
}

export default function () {
  const role = ['', '&role=CUSTOMER', '&role=COLLABORATOR', '&role=ADMIN'][__ITER % 4];
  const response = http.get(`${__ENV.BASE_URL}/admin/users?page=0${role}`, {
    headers: { Authorization: `Bearer ${__ENV.ADMIN_TOKEN}` },
    tags: { name: 'CU06-list-users' },
  });
  check(response, { 'consulta de usuarios exitosa': (result) => result.status === 200 });
  sleep(1);
}
