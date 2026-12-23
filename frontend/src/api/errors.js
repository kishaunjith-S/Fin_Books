/**
 * Turns an Axios error into a sentence for the user.
 * The backend sends RFC 9457 Problem Details, whose "detail" field is written for people.
 */
export function errorMessage(error) {
  const detail = error?.response?.data?.detail
  if (detail) return detail
  if (error?.response) return `The server answered with status ${error.response.status}.`
  return 'Cannot reach the server. Is the backend running?'
}
