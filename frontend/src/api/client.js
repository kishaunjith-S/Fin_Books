import axios from 'axios'

// One shared Axios instance for every backend call.
// baseURL is relative ("/api"), so in development the request goes to Vite,
// which proxies it to Spring Boot (see vite.config.js).
// Later this is where the JWT header and global error handling will go.
const apiClient = axios.create({
  baseURL: '/api',
  timeout: 10000,
})

export default apiClient
