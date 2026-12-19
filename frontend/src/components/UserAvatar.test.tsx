import { afterEach, describe, expect, it } from 'vitest'
import { cleanup, render } from '@testing-library/react'
import UserAvatar from './UserAvatar'

afterEach(() => {
  cleanup()
})

describe('UserAvatar src 검증', () => {
  it('서버 아바타 경로와 blob 미리보기 URL만 img src로 허용한다', () => {
    const apiUrl = '/api/users/avatars/8f3b0e7f-7cae-4b66-b4a3-c62815de4440'
    const first = render(<UserAvatar src={apiUrl} label="사용자" />)
    expect(first.container.querySelector('img')?.getAttribute('src')).toBe(apiUrl)
    cleanup()

    const blobUrl = 'blob:http://localhost:5173/1234-5678'
    const second = render(<UserAvatar src={blobUrl} label="사용자" />)
    expect(second.container.querySelector('img')?.getAttribute('src')).toBe(blobUrl)
  })

  it('허용되지 않은 스킴이나 외부 URL은 img를 렌더링하지 않는다', () => {
    for (const badSrc of [
      'javascript:alert(1)',
      'data:text/html,<script>alert(1)</script>',
      'https://evil.example/tracker.png',
      '/api/users/avatars/../../secret',
    ]) {
      const { container } = render(<UserAvatar src={badSrc} label="사용자" />)
      expect(container.querySelector('img')).toBeNull()
      cleanup()
    }
  })
})
