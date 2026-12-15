// ─── Entorno de PRODUCCIÓN ────────────────────────────────────────────────────
// URLs de AWS API Gateway (stage "test" — mismo que development hasta que se
// cree un stage "prod" separado).
//
// PENDIENTE antes de entregar:
//   1. kafkaAdminBaseUrl: crear el API Gateway para ms-kafka-admin en AWS y
//      reemplazar la URL de abajo con el Invoke URL real.
//   2. redirectSignIn / redirectSignOut: reemplazar con el dominio real del
//      frontend desplegado (CloudFront o Amplify Hosting).
//
// Cómo obtener el Invoke URL de un API Gateway:
//   AWS Console → API Gateway → selecciona la API → Stages → test
//   → copia el "Invoke URL" que aparece arriba.
// ─────────────────────────────────────────────────────────────────────────────

export const environment = {
  production: true,

  // URL del API Gateway que apunta a ms-productos (:8081)
  apiBaseUrl:     'https://52iq3voy8b.execute-api.us-east-1.amazonaws.com/test',

  // URL del API Gateway que apunta a ms-pedidos (:8082)
  pedidosBaseUrl: 'https://ncp6y73mt0.execute-api.us-east-1.amazonaws.com/test',

  // URL del API Gateway que apunta a ms-rabbit-admin (:8083)
  adminBaseUrl:   'https://6b91dqiq83.execute-api.us-east-1.amazonaws.com/test',

  // URL del API Gateway que apunta a ms-kafka-admin (:8084)
  // TODO: reemplazar con el Invoke URL real una vez creado el API Gateway en AWS.
  kafkaAdminBaseUrl: 'https://REEMPLAZAR_API_KAFKA_ADMIN.execute-api.us-east-1.amazonaws.com/test',

  cognito: {
    userPoolId:       'us-east-1_FiIcrh4Jk',
    userPoolClientId: '1gd9dcsatj06co34dpfs8tcrq7',
    domain:           'us-east-1fiicrh4jk.auth.us-east-1.amazoncognito.com',
    // TODO: reemplazar con el dominio real del frontend desplegado.
    redirectSignIn:   'https://REEMPLAZAR_DOMINIO_FRONTEND/',
    redirectSignOut:  'https://REEMPLAZAR_DOMINIO_FRONTEND/',
  }
};
