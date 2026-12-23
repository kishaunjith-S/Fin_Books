import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { describe, expect, it } from 'vitest'
import RecordFormLayout from '../components/form/RecordFormLayout'
import ListPageHeader from '../components/list/ListPageHeader'
import { withAuth } from '../test/withAuth'

const form = {
  isEdit: true, record: { active: true }, recordName: 'SteelCo', loading: false, saving: false,
  handleSubmit: () => {}, toggleActive: () => {}, remove: () => {},
}

function renderAs(role) {
  render(
    <MemoryRouter>
      {withAuth(
        <>
          <ListPageHeader title="Vendors" newPath="/vendors/new" newLabel="New vendor" />
          <RecordFormLayout form={form} listPath="/vendors" listLabel="Vendors" newTitle="New" createLabel="Create">
            <input aria-label="Vendor name" defaultValue="SteelCo" />
          </RecordFormLayout>
        </>,
        { role },
      ).element}
    </MemoryRouter>,
  )
}

describe('what each role sees', () => {
  it('a viewer gets no New, Save or Delete, and cannot type in forms', () => {
    renderAs('VIEWER')
    expect(screen.queryByRole('link', { name: 'New vendor' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Save changes' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Delete' })).not.toBeInTheDocument()
    expect(screen.getByLabelText('Vendor name')).toBeDisabled()
    expect(screen.getByText('You have view-only access.')).toBeInTheDocument()
  })

  it('an accountant gets them all', () => {
    renderAs('ACCOUNTANT')
    expect(screen.getByRole('link', { name: 'New vendor' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save changes' })).toBeInTheDocument()
    expect(screen.getByLabelText('Vendor name')).toBeEnabled()
  })
})
