export const spaceTypes = { LIBRARY: '图书馆', STUDY: '自习室', DISCUSSION: '研讨间' }
export const quietLevels = { QUIET: '安静自习', SOFT: '可轻声交流', DISCUSSION: '可讨论', UNSPECIFIED: '安静程度待补充' }
export interface Discovery {
  spaceType: keyof typeof spaceTypes
  quietLevel: keyof typeof quietLevels
  address: string
  rules: string
}
