// Serverless status endpoint, exposed through API Gateway at GET /lambda/status.
export const handler = async (event) => {
  return {
    statusCode: 200,
    headers: { "content-type": "application/json" },
    body: JSON.stringify({
      service: "crowdflow-status",
      environment: process.env.ENVIRONMENT ?? "unknown",
      runtime: "aws-lambda",
      requestId: event?.requestContext?.requestId ?? null,
      timestamp: new Date().toISOString(),
    }),
  };
};
