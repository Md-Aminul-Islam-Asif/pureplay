import path from 'node:path'
export default {
  poweredByHeader: false,
  outputFileTracingRoot: path.resolve('.'),
  devIndicators: false,
  experimental: { cpus: 2 },
  async headers() {
    return [{source:'/dist/:path*',headers:[
      {key:'Content-Disposition',value:'attachment'},
      {key:'X-Content-Type-Options',value:'nosniff'},
    ]}]
  }
}
