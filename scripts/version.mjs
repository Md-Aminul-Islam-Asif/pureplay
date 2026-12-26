export function version(tag) {
  const match = /^v(0|[1-9]\d{0,4})\.(0|[1-9]\d?)\.(0|[1-9]\d?)$/.exec(tag)
  if (!match) throw Error("Use a vMAJOR.MINOR.PATCH tag with minor and patch below 100")
  const [,major,minor,patch] = match.map(Number)
  const versionCode = major * 10000 + minor * 100 + patch
  if (versionCode < 1) throw Error("Version code must be positive")
  return { versionName: tag.slice(1), versionCode }
}
