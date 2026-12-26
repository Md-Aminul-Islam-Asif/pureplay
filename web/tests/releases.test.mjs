import {test} from 'node:test'
import assert from 'node:assert/strict'
import {validate, absolute} from '../lib/releases.mjs'
import {version} from '../../scripts/version.mjs'
const info = {versionName:'1.0.0',versionCode:10000,apkUrl:'/dist/pure.apk',sha256:'a'.repeat(64),size:42112,
  releaseDate:'2026-11-21',forceUpdate:false,changelog:'New'}
test('version tags produce predictable upgrade order',()=>{
  assert.equal(version('v1.0.0').versionCode,10000)
  assert.ok(version('v2.0.0').versionCode > version('v1.99.99').versionCode)
  for(const bad of ['v1.0','v0.0.0','v1.100.1','v1.0.2-beta','v01.0.0']) assert.throws(()=>version(bad))
})
test('all URLs use the configured origin for local builds',()=>{
  const local = validate({...info,arm64:{...info,apkUrl:'/dist/arm.apk'}})
  const remote = absolute(local,'https://family.example')
  assert.equal(remote.apkUrl,'https://family.example/dist/pure.apk')
  assert.equal(remote.arm64.apkUrl,'https://family.example/dist/arm.apk')
})
test('invalid hashes, versions and off-site APKs are rejected',()=>{
  const repo = 'family/pureplay'
  const link = 'https://github.com/family/pureplay/releases/download/v1.0.0/pure.apk'
  assert.equal(validate({...info,apkUrl:link},repo).apkUrl,link)
  assert.throws(()=>validate({...info,apkUrl:link},'other/repo'))
  for(const change of [{apkUrl:'/dist/../pure.apk'},{sha256:'abc'},{versionCode:-1},{arm64:{apkUrl:'http://example.org/d.apk'}}])
    assert.throws(()=>validate({...info,...change}))
})
