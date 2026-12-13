import { defaultTheme, defineUserConfig } from 'vuepress'

const base = '/Amarok-Hider/'

const english = [
  { text: 'Introduction', link: '/intro.html' },
  { text: 'Download', link: '/download.html' },
  { text: 'AppHider Setup', link: '/hideapp.html' },
  { text: 'FAQ', link: '/faq.html' },
  { text: 'API', link: '/api.html' },
  { text: 'Privacy Policy', link: '/privacy_policy.html' },
]

const chinese = [
  { text: '介绍', link: '/zh-CN/intro.html' },
  { text: '下载', link: '/zh-CN/download.html' },
  { text: '应用隐藏指南', link: '/zh-CN/hideapp.html' },
  { text: '常见问题', link: '/zh-CN/faq.html' },
  { text: 'API', link: '/zh-CN/api.html' },
  { text: '隐私政策', link: '/zh-CN/privacy_policy.html' },
]

export default defineUserConfig({
  base,
  title: 'Amarok',
  head: [['link', { rel: 'icon', href: base + 'logo.svg' }]],
  locales: {
    '/': {
      lang: 'en-US',
      description: 'Hide your private files and apps with a single click',
    },
    '/zh-CN/': {
      lang: 'zh-CN',
      description: '一键隐藏隐私文件与应用',
    },
  },
  theme: defaultTheme({
    logo: '/logo.svg',
    logoDark: '/logo_dark.svg',
    repo: 'deltazefiro/Amarok-Hider',
    docsDir: 'docs/user',
    locales: {
      '/': {
        selectLanguageName: 'English',
        navbar: [{ text: 'Home', link: '/' }, ...english],
        sidebar: english.map(({ link }) => link),
      },
      '/zh-CN/': {
        selectLanguageName: '简体中文',
        selectLanguageText: '语言',
        editLinkText: '编辑此页',
        navbar: [{ text: '主页', link: '/zh-CN/' }, ...chinese],
        sidebar: chinese.map(({ link }) => link),
      },
    },
  }),
})
