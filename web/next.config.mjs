import path from 'node:path'
const pages = process.env.GITHUB_PAGES === 'true'
export default {
  poweredByHeader: false,
  outputFileTracingRoot: path.resolve('.'),
  devIndicators: false,
  experimental: { cpus: 2 },
  ...(pages
    ? { output: 'export', basePath: process.env.PAGES_BASE_PATH ?? '/pureplay', images: { unoptimized: true } }
    : {
        async headers() {
          return [{source:'/dist/:path*',headers:[
            {key:'Content-Disposition',value:'attachment'},
            {key:'X-Content-Type-Options',value:'nosniff'},
          ]}]
        }
      }),
}
