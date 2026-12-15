// Desarrollo local: el frontend llama directo a los microservicios en este PC.
// Para usar API Gateway en AWS: npm run start:aws (environment.aws.ts).
export const environment = {
  production: false,

  apiBaseUrl:        'http://localhost:8081',
  pedidosBaseUrl:    'http://localhost:8082',
  adminBaseUrl:      'http://localhost:8083',
  kafkaAdminBaseUrl: 'http://localhost:8084',

  cognito: {
    userPoolId:       'us-east-1_FiIcrh4Jk',
    userPoolClientId: '1gd9dcsatj06co34dpfs8tcrq7',
    domain:           'us-east-1fiicrh4jk.auth.us-east-1.amazoncognito.com',
    redirectSignIn:   'http://localhost:4200/',
    redirectSignOut:  'http://localhost:4200/',
  }
};
