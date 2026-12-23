import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import Pagination from './Pagination'

function pageOf(page, count, totalElements, size = 20) {
  return {
    content: Array.from({ length: count }, (_, i) => ({ id: i })),
    page,
    size,
    totalElements,
    totalPages: Math.ceil(totalElements / size),
  }
}

describe('Pagination', () => {
  it('renders nothing when there are no results', () => {
    const { container } = render(<Pagination data={pageOf(0, 0, 0)} onPageChange={() => {}} />)
    expect(container).toBeEmptyDOMElement()
  })

  it('on the first of two pages: shows the range and only allows Next', async () => {
    const onPageChange = vi.fn()
    render(<Pagination data={pageOf(0, 20, 25)} onPageChange={onPageChange} />)

    expect(screen.getByText('1–20 of 25')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Previous' })).toBeDisabled()

    await userEvent.click(screen.getByRole('button', { name: 'Next' }))
    expect(onPageChange).toHaveBeenCalledWith(1)
  })

  it('on the last page: shows the partial range and only allows Previous', async () => {
    const onPageChange = vi.fn()
    render(<Pagination data={pageOf(1, 5, 25)} onPageChange={onPageChange} />)

    expect(screen.getByText('21–25 of 25')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Next' })).toBeDisabled()

    await userEvent.click(screen.getByRole('button', { name: 'Previous' }))
    expect(onPageChange).toHaveBeenCalledWith(0)
  })
})
