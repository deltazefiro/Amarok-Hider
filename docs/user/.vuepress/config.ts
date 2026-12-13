import { defaultTheme, defineUserConfig } from 'vuepress'

const base = '/Amarok-Hider/'

const english = [
  { text: 'Get started', link: '/intro.html' },
  { text: 'Download', link: '/download.html' },
  {
    text: 'Guides',
    children: [
      { text: 'Hide files', link: '/hidefile.html' },
      { text: 'Hide apps', link: '/hideapp.html' },
      { text: 'Intent API', link: '/api.html' },
    ],
  },
  { text: 'FAQ', link: '/faq.html' },
  { text: 'Privacy Policy', link: '/privacy_policy.html' },
]

const chinese = [
  { text: '快速上手', link: '/zh-CN/intro.html' },
  { text: '下载', link: '/zh-CN/download.html' },
  {
    text: '使用指南',
    children: [
      { text: '隐藏文件', link: '/zh-CN/hidefile.html' },
      { text: '隐藏应用', link: '/zh-CN/hideapp.html' },
      { text: 'Intent API', link: '/zh-CN/api.html' },
    ],
  },
  { text: '常见问题', link: '/zh-CN/faq.html' },
  { text: '隐私政策（英文）', link: '/zh-CN/privacy_policy.html' },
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
        navbar: english,
        sidebar: english,
      },
      '/zh-CN/': {
        selectLanguageName: '简体中文',
        selectLanguageText: '语言',
        editLinkText: '编辑此页',
        navbar: chinese,
        sidebar: chinese,
      },
    },
  }),
})
